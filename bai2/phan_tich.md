# Phân tích lỗi xác thực JWT trong hệ thống Quản lý hàng tồn kho

## Mô tả vấn đề

Hệ thống quản lý hàng tồn kho sử dụng JWT kết hợp với Spring Security để bảo vệ các API như:

- Thêm sản phẩm
- Cập nhật số lượng sản phẩm
- Xóa sản phẩm

Mặc dù người dùng đã gửi JWT hợp lệ trong Header `Authorization`, hệ thống vẫn trả về lỗi:

```text
403 Forbidden
```

hoặc không nhận diện được thông tin xác thực từ JWT.

Nguyên nhân xuất phát từ sự không nhất quán giữa cách `JwtAuthenticationFilter` gọi phương thức `validateToken()` và cách phương thức này được thiết kế trong `JwtTokenProvider`.

---

## Phân tích luồng xác thực JWT

Trong `JwtAuthenticationFilter`, hệ thống lấy JWT từ Header:

```java
String jwt = getJwtFromRequest(request);
```

Sau đó kiểm tra tính hợp lệ của token:

```java
if (StringUtils.hasText(jwt) && tokenProvider.validateToken(jwt, null)) {
```

Nếu token hợp lệ, chương trình mới tiếp tục:

```java
String username = tokenProvider.getUsernameFromJWT(jwt);
UserDetails userDetails = userDetailsService.loadUserByUsername(username);
```

Tuy nhiên đoạn mã này sẽ không được thực thi nếu `validateToken()` trả về `false` hoặc phát sinh ngoại lệ.

---

## Điểm không nhất quán giữa JwtAuthenticationFilter và JwtTokenProvider

Theo thiết kế thông thường của `JwtTokenProvider`, phương thức `validateToken()` có dạng:

```java
public boolean validateToken(String token, UserDetails userDetails)
```

Bên trong phương thức này thường thực hiện các bước:

```java
String username = extractUsername(token);

return username.equals(userDetails.getUsername())
       && !isTokenExpired(token);
```

Điều này có nghĩa là phương thức cần một đối tượng `UserDetails` hợp lệ để:

1. So sánh username trong JWT với username của người dùng.
2. Kiểm tra token có thuộc về người dùng đó hay không.
3. Kiểm tra token còn hiệu lực hay không.

Tuy nhiên trong `JwtAuthenticationFilter`, giá trị được truyền vào lại là:

```java
tokenProvider.validateToken(jwt, null);
```

Tức là:

```java
userDetails = null
```

---

## Hậu quả của việc truyền null

Khi `validateToken()` thực hiện:

```java
userDetails.getUsername()
```

sẽ xảy ra một trong hai trường hợp:

### Trường hợp 1: Ném NullPointerException

```java
username.equals(userDetails.getUsername())
```

Do `userDetails` bằng `null`, chương trình sẽ phát sinh:

```text
NullPointerException
```

Exception này bị bắt bởi khối:

```java
catch (Exception ex)
```

và hệ thống không thiết lập Authentication.

---

### Trường hợp 2: Trả về false

Nếu lập trình viên đã xử lý null:

```java
if(userDetails == null){
    return false;
}
```

thì:

```java
tokenProvider.validateToken(jwt, null)
```

luôn trả về:

```java
false
```

Khi đó đoạn mã phía dưới sẽ không bao giờ được thực hiện:

```java
String username = tokenProvider.getUsernameFromJWT(jwt);
UserDetails userDetails = userDetailsService.loadUserByUsername(username);
```

---

## Tác động đến SecurityContextHolder

Do việc kiểm tra token thất bại nên hệ thống không tạo đối tượng Authentication:

```java
UsernamePasswordAuthenticationToken authentication
```

và cũng không gọi:

```java
SecurityContextHolder.getContext()
                     .setAuthentication(authentication);
```

Kết quả là Spring Security xem request hiện tại là:

```text
Unauthenticated Request
```

Khi truy cập API được bảo vệ, hệ thống sẽ phản hồi:

```text
403 Forbidden
```

hoặc yêu cầu xác thực lại.

---

## Nguyên nhân gốc rễ

Nguyên nhân chính là `JwtAuthenticationFilter` gọi:

```java
tokenProvider.validateToken(jwt, null);
```

trong khi phương thức `validateToken()` được thiết kế để nhận một đối tượng `UserDetails` hợp lệ nhằm so sánh username và kiểm tra tính hợp lệ của token.

Việc truyền `null` khiến quá trình xác thực không thể thực hiện đúng, dẫn đến token bị từ chối mặc dù JWT thực tế là hợp lệ.

---

## Kết luận

Lỗi xác thực xảy ra do sự không nhất quán giữa `JwtAuthenticationFilter` và `JwtTokenProvider`. Phương thức `validateToken()` yêu cầu một đối tượng `UserDetails` để xác minh username trong JWT, nhưng `JwtAuthenticationFilter` lại truyền giá trị `null`. Điều này làm cho việc kiểm tra token thất bại, ngăn cản quá trình thiết lập `Authentication` vào `SecurityContextHolder`. Kết quả là Spring Security không nhận diện được người dùng đã đăng nhập và trả về lỗi `403 Forbidden` khi truy cập các API được bảo vệ.
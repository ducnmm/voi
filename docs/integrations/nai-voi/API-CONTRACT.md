# Hợp đồng API v3 cho Nai → Voi

Contract v3 được thiết kế **tinh gọn và thống nhất** với schema kèo native của Voi. Đối chiếu `/openapi.json` trên API để xem đầy đủ schema live.

## 1. Địa chỉ & xác thực

```text
POST {API_ORIGIN}/v1/integrations/community-listings/batch
Authorization: Bearer <integration-key>
Content-Type: application/json
```

Integration key có dạng `voi_int.<keyId>.<secret>`, được cấp riêng cho `IntegrationClient` (`nai-scanner`), giới hạn quyền `community:read` / `community:write` và chỉ có phạm vi trên các `sourceId` đã cấu hình.

## 2. Các endpoint chính

| Endpoint | Quyền | Mục đích |
| --- | --- | --- |
| `GET /v1/integrations/community-listings/catalog` | Bot read | Tải bảng 9 bậc trình độ, danh sách khu vực (`hcm`, `ha-noi`, `da-nang`) và **danh mục sân chuẩn (`VERIFIED`) kèm aliases**. |
| `POST /v1/integrations/community-listings/batch` | Bot write + source scope | Upsert kèo v3 (`schemaVersion: 3`) hoặc báo xóa (`SOURCE_DELETED`). |
| `GET /v1/integrations/community-listings?sourceId=...&needsRecheck=true` | Bot read + source scope | Danh sách kèo chưa diễn ra cần đọc lại trạng thái. |
| `GET /v1/integrations/community-listings/:id` | Bot read + source scope | Kiểm tra trạng thái hiện tại của một kèo. |

## 3. Quy tắc dữ liệu cốt lõi (v3)

1. **Thời gian (`startsAt`) — BẮT BUỘC:**
   - Định dạng ISO 8601 có timezone offset (ví dụ `2026-12-21T19:00:00+07:00`).
   - **Bài không xác định được ngày/giờ cụ thể -> BỎ QUA**, không gửi lên API. Bài có `startsAt` quá khứ khi tạo mới sẽ bị từ chối (`START_NOT_IN_FUTURE`).
   - `endsAt`: tùy chọn (`null` nếu bài không ghi giờ kết thúc).

2. **Sân & Khu vực (Chiến lược A ưu tiên → Chiến lược B dự phòng):**
   - **Chiến lược A (Ưu tiên):** Gọi `/catalog` trước, so khớp sân trong bài với danh sách sân chuẩn (`VERIFIED`) và gửi **`venueId`**. Toàn bộ tên sân, địa chỉ, quận/huyện, thành phố và tọa độ bản đồ được Voi tự suy ra từ `Venue`.
   - **Chiến lược B (Khi gặp sân mới chưa có trong catalog):** Gửi `venueId: null` kèm object `venue`:
     ```json
     "venue": {
       "name": "Sân Cầu Lông Kỳ Hòa",
       "address": "238 Đường 3/2, Quận 10, TP.HCM",
       "district": "Quận 10",
       "areaCode": "hcm"
     }
     ```
     Voi sẽ tự đối chiếu alias/tên sân; nếu chưa có sẽ tự tạo một `Venue` nháp (`UNVERIFIED`) để bài không bị mất và các bài sau tại cùng sân tự động gộp về cùng một `venueId`.

3. **Trình độ (`skillLevels`) — Mảng chuẩn hóa 9 bậc VN:**
   - Chọn **1 hoặc nhiều** giá trị từ danh sách chuẩn:
     `OPEN` (Mọi trình độ), `NEWBIE` (Mới chơi), `YEU` (Yếu), `TBY` (TBY), `TB_MINUS` (TB-), `TB` (TB), `TB_PLUS` (TB+), `TBK` (TBK), `KHA` (Khá).
   - Ví dụ: bài ghi *"tuyển TBY đến TB"* → `["TBY", "TB_MINUS", "TB"]`. Bài ghi *"TB+ tới Khá"* → `["TB_PLUS", "TBK", "KHA"]`. Bài không ghi trình độ → `["OPEN"]`.

4. **Chủ kèo & Liên hệ (`hostPhone` chuẩn):**
   - `hostPhone`: **chỉ cần 1 số điện thoại chuẩn** (ví dụ `"0909123456"`, chấp nhận `+84...` hoặc dấu chấm/cách vì BE sẽ chuẩn hóa về `0xxxxxxxxx`). App Voi (iOS/Android/Web) tự tạo cả 2 nút **Gọi điện (`tel:`)** và **Nhắn Zalo (`https://zalo.me/...`)** từ số này. Nếu bài không có SĐT → `null`.
   - `organizerName`: tên chủ kèo để tham chiếu hiển thị (`null` nếu không rõ).

5. **Chi phí, số slot, mô tả & ảnh bài đăng (tùy chọn):**
   - `feeVnd`: số nguyên VND (ví dụ `75000`), hoặc `null` nếu bài ghi nam/nữ khác nhau / chia sân / không ghi → App tự hiển thị **"Thương lượng"**.
   - `requestedPlayers`: số lượng slot tuyển (`null` nếu không rõ).
   - `description`: mô tả ngắn gọn (tối đa 2.000 ký tự, `null` nếu không cần).
   - `title`: tùy chọn (nếu để `null`, Voi tự ghép `"{Tên sân} · {Trình độ}"`).
   - `imageUrls`: tùy chọn, tối đa **4 URL ảnh HTTPS** từ bài gốc Facebook khi bài có **ảnh sân hoặc ảnh đánh cầu thật**. Bỏ qua ảnh mã QR chuyển khoản, ảnh meme, ảnh chỉ có chữ. Voi API sẽ tự tải ảnh về lưu vĩnh viễn tại `/app/uploads`. Nếu bài không có ảnh phù hợp thì bỏ qua field này (hoặc gửi `[]`) — App tự fallback 3 tầng: ảnh bài đăng → ảnh sân chuẩn (`Venue.imageUrl`) → ảnh bìa sân mặc định.

## 4. Payload mẫu (v3)

```json
{
  "schemaVersion": 3,
  "runId": "nai-2026-12-20T14:00:00Z",
  "dryRun": false,
  "items": [
    {
      "operationId": "c563631c-684b-451f-a260-1c6a792b409d",
      "action": "UPSERT",
      "sourceId": "configured-source-id",
      "sourcePostId": "123456789012345",
      "sourceUrl": "https://www.facebook.com/groups/987654321098765/posts/123456789012345/",
      "sourcePostedAt": "2026-12-20T08:30:00+07:00",
      "sourceUpdatedAt": null,
      "observedAt": "2026-12-20T14:00:00+07:00",
      "listing": {
        "title": "Giao lưu tối 19h–21h tại The B Hòa Bình",
        "description": "2 sân thảm, cầu Hải Yến, tuyển thêm 3 bạn đánh vui vẻ.",
        "startsAt": "2026-12-21T19:00:00+07:00",
        "endsAt": "2026-12-21T21:00:00+07:00",
        "timeZone": "Asia/Ho_Chi_Minh",
        "venueId": "venue-hcm-the-b-hoa-binh",
        "venue": null,
        "skillLevels": ["TBY", "TB_MINUS", "TB"],
        "feeVnd": null,
        "requestedPlayers": 3,
        "organizerName": "Minh Tuấn",
        "hostPhone": "0909123456",
        "imageUrls": [
          "https://scontent.fsgn5-1.fna.fbcdn.net/v/t39.30808-6/court-photo.jpg"
        ],
        "sourceStatus": "RECRUITING"
      }
    }
  ]
}
```

## 5. Xóa bài nguồn (`SOURCE_DELETED`)

```json
{
  "operationId": "d92e8e21-0001-4a0f-8d0a-5b1122334455",
  "action": "SOURCE_DELETED",
  "sourceId": "configured-source-id",
  "sourcePostId": "123456789012345",
  "sourceUrl": "https://www.facebook.com/groups/987654321098765/posts/123456789012345/",
  "observedAt": "2026-12-20T15:00:00+07:00"
}
```

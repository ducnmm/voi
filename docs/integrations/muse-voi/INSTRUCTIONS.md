# Muse → Voi: hướng dẫn thu thập & đẩy kèo (Contract v3)

- API: `https://api-voi.up.railway.app`
- Web: `https://web-production-6ad62.up.railway.app/`

Đọc `API-CONTRACT.md` và `shared-schema.ts` trước khi chạy. Luôn dùng `schemaVersion: 3`.

## 1. Tải danh mục sân & trình độ trước mỗi lượt chạy

```sh
python3 submit.py catalog --config runtime.json --key-file /secure/voi-key
```

Catalog trả về:
- `levels`: 9 bậc trình độ chuẩn (`OPEN`, `NEWBIE`, `YEU`, `TBY`, `TB_MINUS`, `TB`, `TB_PLUS`, `TBK`, `KHA`).
- `areas`: các mã khu vực hợp lệ (`hcm`, `ha-noi`, `da-nang`).
- `venues`: toàn bộ sân chuẩn (`VERIFIED`) kèm `id`, `name`, `address`, `district`, `areaCode`, `aliases`.

## 2. Quy tắc trích xuất gọn sạch

1. **Chỉ lấy bài có ngày giờ rõ ràng trong tương lai:** bài không rõ ngày/giờ hoặc lịch lặp không rõ ngày tiếp theo → **bỏ qua hoàn toàn**, không gửi `startsAt: null`.
2. **Sân (Chiến lược A → B):**
   - Khớp sân trong bài với danh sách `venues` từ `/catalog` → điền `venueId` và để `venue: null`.
   - Nếu sân chưa có trong catalog → để `venueId: null` và điền `venue: { name, address, district, areaCode }` (Voi sẽ tự tạo sân nháp `UNVERIFIED` để không bỏ sót kèo).
3. **Trình độ (`skillLevels`):**
   - Chọn 1 hoặc nhiều mã trong 9 bậc chuẩn. Ví dụ:
     - "Yếu - TBY" → `["YEU", "TBY"]`
     - "TBY đến TB" → `["TBY", "TB_MINUS", "TB"]`
     - "TB+ / TBK" → `["TB_PLUS", "TBK"]`
     - "Mọi trình độ" / không nêu → `["OPEN"]`
4. **Liên hệ (`hostPhone`):**
   - Lấy đúng 1 SĐT di động/Zalo của chủ kèo (`"0909123456"`), không gửi mảng contacts. Nếu bài không có SĐT → `null`.
   - `organizerName`: tên chủ bài để tham chiếu (`null` nếu không rõ).
5. **Chi phí (`feeVnd`):**
   - Có 1 mức giá rõ/người → gửi số VND (ví dụ `75000`).
   - Chia sân/nam nữ khác nhau/không ghi → gửi `null` (app hiển thị **"Thương lượng"**).
6. **Ảnh bài đăng (`imageUrls`, tùy chọn):**
   - Nếu bài gốc Facebook có **ảnh sân hoặc ảnh đánh cầu thật**, gửi tối đa **4 URL HTTPS** trong `listing.imageUrls`. Voi API tự tải và lưu ảnh về server của Voi.
   - **Bỏ qua** ảnh mã QR chuyển khoản, ảnh meme, ảnh chữ/banner quảng cáo. Nếu bài không có ảnh sân thật thì **không cần gửi** `imageUrls` (app tự dùng ảnh sân chuẩn hoặc ảnh bìa mặc định).
7. **Không cần gửi `rawText`, `evidence`, `contacts`, `feeBasis`, `scheduleKind`, `skillProposal` nữa.**

## 3. Kiểm tra & gửi batch

```sh
python3 submit.py validate --config runtime.json --file payload.json
python3 submit.py batch --config runtime.json --key-file /secure/voi-key --file payload.json
python3 submit.py batch --config runtime.json --key-file /secure/voi-key --file payload.json --apply
```

Kiểm tra danh sách bài cần đọc lại (recheck):

```sh
python3 submit.py recheck --config runtime.json --key-file /secure/voi-key --source-id SOURCE_ID
```

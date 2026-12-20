# Nai → Voi: hướng dẫn thu thập & đẩy kèo tự chủ (Contract v3)

- API: `https://api-voi.up.railway.app`
- Web: `https://web-production-6ad62.up.railway.app/`
- Hot Skill cho Nai: `.nai/skills/voi-community-scan/SKILL.md`

Đọc `API-CONTRACT.md` và `shared-schema.ts` trước khi chạy. Luôn dùng `schemaVersion: 3`.

## 1. Khởi tạo box Nai (1 lần duy nhất)

```sh
# Tạo box persistent riêng cho quét kèo Voi (~220 MiB RAM khi chạy, 0 RAM khi stop)
nai up voi-scanner

# Lưu mật khẩu Facebook dạng blind secret trong macOS Keychain (tùy chọn)
nai secret set voi-scanner fb_pw --origin https://www.facebook.com/

# Đăng ký hot skill từ repo Voi
nai skill add ./.nai/skills/voi-community-scan

# Mở Live Viewer để đăng nhập Facebook lần đầu (cookie giữ nguyên sau khi stop/resume)
nai open voi-scanner
```

Đặt `runtime.json` (copy từ `runtime.example.json`) và key `voi_int.*` (mode `0600`) vào thư mục bí mật ngoài git, ví dụ `~/.config/voi-nai/`:
- `~/.config/voi-nai/runtime.json`
- `~/.config/voi-nai/voi-key` (`chmod 600`)
- `~/.config/voi-nai/state.json` (tự tạo tự động với mode `0600` để lưu checkpoint & run log)

## 2. Lệnh thao tác với `submit.py`

```sh
# 1) Tải danh mục sân chuẩn & 9 bậc trình độ trước mỗi lượt chạy
python3 submit.py catalog --config ~/.config/voi-nai/runtime.json --key-file ~/.config/voi-nai/voi-key

# 2) Xem checkpoint từng nguồn & trạng thái các lượt chạy trước
python3 submit.py state --config ~/.config/voi-nai/runtime.json
python3 submit.py summary --config ~/.config/voi-nai/runtime.json

# 3) Lấy danh sách bài chưa diễn ra cần đọc lại (recheck)
python3 submit.py recheck --config ~/.config/voi-nai/runtime.json --key-file ~/.config/voi-nai/voi-key --source-id SOURCE_ID

# 4) Preflight offline -> dry-run trên API -> áp dụng thật (tự cập nhật checkpoint + run log)
python3 submit.py validate --config ~/.config/voi-nai/runtime.json --file /tmp/voi-batch.json
python3 submit.py batch --config ~/.config/voi-nai/runtime.json --key-file ~/.config/voi-nai/voi-key --file /tmp/voi-batch.json
python3 submit.py batch --config ~/.config/voi-nai/runtime.json --key-file ~/.config/voi-nai/voi-key --file /tmp/voi-batch.json --apply
```

## 3. Quy tắc trích xuất gọn sạch

1. **Chỉ lấy bài có ngày giờ rõ ràng trong tương lai:** bài không rõ ngày/giờ hoặc lịch lặp không rõ ngày tiếp theo → **bỏ qua hoàn toàn**, không gửi `startsAt: null`.
2. **Sân (Chiến lược A → B):**
   - Khớp sân trong bài với danh sách `venues` từ `/catalog` → điền `venueId` và để `venue: null`.
   - Nếu sân chưa có trong catalog → để `venueId: null` và điền `venue: { name, address, district, areaCode }` (Voi sẽ tự tạo sân nháp `UNVERIFIED` để không bỏ sót kèo).
3. **Trình độ (`skillLevels`):** Chọn 1 hoặc nhiều mã trong 9 bậc chuẩn (`OPEN`, `NEWBIE`, `YEU`, `TBY`, `TB_MINUS`, `TB`, `TB_PLUS`, `TBK`, `KHA`).
4. **Liên hệ (`hostPhone`):** Lấy đúng 1 SĐT di động/Zalo của chủ kèo (`"0909123456"`). Không có SĐT → `null`.
5. **Chi phí (`feeVnd`):** Có 1 mức giá rõ/người → số nguyên VND; chia sân/nam nữ khác nhau/không ghi → `null` (app hiển thị **"Thương lượng"**).
6. **Ảnh bài đăng (`imageUrls`, tùy chọn):** Tối đa **4 URL HTTPS** ảnh sân/đánh cầu thật; bỏ qua QR chuyển khoản, meme, banner chữ.

## 4. Chạy tự động 1 lệnh (tự bật box → quét → đóng băng về 0 RAM)

```sh
bash docs/integrations/nai-voi/run-nai-scan.sh
```

Xem chi tiết cấp key, cắt chuyển từ Muse và cài lịch `launchd`/cron tại [hướng dẫn vận hành Nai](../nai-community-listings.md).

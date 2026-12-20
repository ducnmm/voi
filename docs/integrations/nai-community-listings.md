# Kết nối Nai với kèo cộng đồng Voi (tự chủ hoàn toàn)

Thay vì phụ thuộc nền tảng bên ngoài (Muse), Voi sử dụng **[Nai](https://github.com/ducnmm/nai)** — sandbox Linux desktop + headed Chromium chạy tự chủ (~220 MiB RAM, đóng băng về 0 RAM giữa các lượt quét, bật lại trong ~0.4s) với **blind Keychain secrets**, **Cold → Hot skills** và **`ask_human` takeover** khi gặp đăng nhập/2FA Facebook.

API Voi nhận JSON theo **Contract v3**, kiểm tra dữ liệu và xuất bản kèo đủ điều kiện. Người tổ chức bài gốc không cần tài khoản Voi.

## 1. Địa chỉ API & xác thực

```text
POST {API_ORIGIN}/v1/integrations/community-listings/batch
Authorization: Bearer <integration-key>
Content-Type: application/json
```

Chi tiết schema và lệnh client: [hợp đồng Nai v3](nai-voi/API-CONTRACT.md), [hướng dẫn chạy](nai-voi/INSTRUCTIONS.md) và [Hot Skill](../../.nai/skills/voi-community-scan/SKILL.md).

## 2. Chuẩn bị nguồn & cấp khóa cho Nai

Cách nhanh nhất (tự cấp/tái sử dụng `nai-scanner`, gán toàn bộ nguồn `ingestEnabled`, sinh key 90 ngày mode `0600`, ghi `runtime.json` và tự kiểm chứng `/catalog`):

```sh
# Production (sau khi đăng nhập 1 lần qua `npx railway login`):
bash docs/integrations/nai-voi/bootstrap-nai-client.sh --railway
```

Hoặc thao tác thủ công từng bước trong `apps/api` (sau khi build shared/API và trỏ `DATABASE_URL` tới đúng môi trường):

```sh
node scripts/community-admin.mjs area:upsert --code hcm --label 'TP. Hồ Chí Minh' --actor operator
node scripts/community-admin.mjs source:upsert --file /secure/source.json --actor operator
node scripts/community-admin.mjs client:create --name nai-scanner --actor operator
node scripts/community-admin.mjs client:grant --client CLIENT_ID --source SOURCE_ID --actor operator
node scripts/community-admin.mjs key:issue --client CLIENT_ID --out ~/.config/voi-nai/voi-key --days 90 --actor operator
```

`source.json` mẫu:

```json
{
  "id": "pilot-source",
  "externalGroupId": "123456789012345",
  "name": "Nhóm cầu lông TP.HCM",
  "url": "https://www.facebook.com/groups/123456789012345/",
  "ingestEnabled": true,
  "publicEnabled": false
}
```

- `publicEnabled: false` cho phép nạp dữ liệu thử trước mà chưa hiện công khai. Khi kiểm tra đạt, đổi thành `true` rồi chạy lại `source:upsert`.
- Key `voi_int.*` chỉ ghi một lần vào file `0600` (không bao giờ in stdout hay lưu vào git).
- **Cắt chuyển từ Muse sang Nai:** cấp `IntegrationClient` mới `nai-scanner` → test `--dry-run` → chạy thật 1–2 lượt ổn định → thu hồi client cũ bằng `node scripts/community-admin.mjs client:disable --client OLD_MUSE_CLIENT_ID --actor operator`. Dữ liệu bài đã nhập trước đó giữ nguyên vì gắn theo `sourceId` và `(platform, sourcePostId)`.

## 3. Dựng box Nai & Hot Skill

```sh
# 1) Tạo persistent box cho trình duyệt Facebook
nai up voi-scanner

# 2) Tùy chọn: lưu mật khẩu Facebook dạng blind secret trong macOS Keychain
nai secret set voi-scanner fb_pw --origin https://www.facebook.com/

# 3) Đăng ký hot skill từ repo Voi
nai skill add ./.nai/skills/voi-community-scan

# 4) Đăng nhập Facebook lần đầu trong Live Viewer (hoặc Nai.app)
nai open voi-scanner

# 5) Đóng băng về 0 RAM khi chưa quét
nai stop voi-scanner
```

Cấu hình `~/.config/voi-nai/runtime.json` dựa theo [runtime.example.json](nai-voi/runtime.example.json) (điền danh sách `sources`, `areas` và đường dẫn `stateFile`).

## 4. Chạy quét định kỳ (tự chủ trên Mac / Linux)

Dùng script [run-nai-scan.sh](nai-voi/run-nai-scan.sh) — tự đánh thức box `voi-scanner`, chạy agent với skill `voi-community-scan` và `trap` đóng băng box về 0 RAM ngay khi xong:

```sh
# Chạy thử 1 lượt (mặc định dùng Claude Code; có thể đổi bằng NAI_AGENT_CMD)
VOI_NAI_CONFIG=~/.config/voi-nai/runtime.json \
VOI_NAI_KEY_FILE=~/.config/voi-nai/voi-key \
bash docs/integrations/nai-voi/run-nai-scan.sh
```

Kiểm tra sức khỏe các nguồn & lịch sử 10 lượt chạy gần nhất:

```sh
python3 docs/integrations/nai-voi/submit.py summary --config ~/.config/voi-nai/runtime.json
```

Gợi ý đặt lịch 2 giờ/lần trên Linux/macOS (`crontab -e` hoặc `launchd`):

```cron
0 */2 * * * VOI_NAI_CONFIG=$HOME/.config/voi-nai/runtime.json VOI_NAI_KEY_FILE=$HOME/.config/voi-nai/voi-key /path/to/voi/docs/integrations/nai-voi/run-nai-scan.sh >> /tmp/voi-nai-scan.log 2>&1
```

## 5. Quản lý báo sai & retention

```sh
node scripts/community-admin.mjs reports:list
node scripts/community-admin.mjs listing:suppress --id LISTING_ID --reason 'Yêu cầu gỡ' --actor operator
node scripts/community-admin.mjs report:resolve --id REPORT_ID --reason 'Đã xử lý' --actor operator
node scripts/community-admin.mjs listing:restore --id LISTING_ID --reason 'Đã kiểm tra lại' --actor operator
node scripts/community-admin.mjs retention --actor operator
```

## 6. Biến môi trường API

| Biến | Mục đích |
| --- | --- |
| `COMMUNITY_LISTINGS_INGEST_ENABLED` | Bật/tắt toàn bộ luồng bot, mặc định `true`. |
| `COMMUNITY_LISTINGS_PUBLIC_ENABLED` | Bật/tắt public catalogue API, mặc định `true`. |
| `COMMUNITY_LISTINGS_WEB_ORIGIN` | Origin HTTPS của web để tạo `publicUrl`. |
| `COMMUNITY_LISTINGS_STALE_HOURS` | Sau bao nhiêu giờ chưa kiểm tra thì hiện cảnh báo cũ; mặc định `4`. |

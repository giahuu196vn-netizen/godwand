# God Wand (Paper 26.2 / Java 25)

Plugin xoay quanh **một món duy nhất: God Wand**. Mọi chiêu chọn bằng vòng chọn (radial wheel) của gậy.
Bản cũ (có Spatial Path, Earth Drill, Singularity, Supernova, Silent Gate...) được sao lưu ở `GodWand-v1.2-backup.zip`; các chiêu đó đã bị xoá khỏi plugin.

## Cách build
Đẩy thư mục lên GitHub, tab **Actions** sẽ build ra `.jar` (file `build/libs/GodWand-*.jar`). Bỏ `.jar` vào `plugins/`, cài thêm PacketEvents nếu muốn rung màn hình/FOV (không bắt buộc).

## Điều khiển
| Thao tác | Tác dụng |
|---|---|
| **F** | mở vòng chọn, F lần nữa để xác nhận (cuộn chuột hoặc xoay camera để chọn ô) |
| Chuột phải | dùng chiêu; khi chiêu đang chờ thì **thả/bắn/giải phóng** |
| Chuột trái | huỷ chiêu (riêng Hollow Purple: chuột trái = quả XANH) |
| Shift | dừng mưa kiếm / ném khối / Heavenly Judgment |
| Shift + chuột phải | đổi chiêu nhanh |

## 14 chiêu (ô trên vòng chọn theo đúng thứ tự này)
| # | Chiêu (`skills.<tên>` trong config) | Mô tả | Class |
|---|---|---|---|
| 1 | `babylon_sword_barrage` | Bức tường/vòm vòng tròn đồng tâm vàng; chuột phải: kiếm vàng lao ra; nhịp chớp trắng-đen; Shift dừng | `BabylonRun` |
| 2 | `golden_sword_pillars` | Xoáy vàng trên trời -> chớp -> 1 cột kiếm khổng lồ + 8 cột lớn + ~120 kiếm nhỏ cắm đất | `SwordPillarsRun` |
| 3 | `stone_cannon` | Cầu năng lượng nâu/cam (cấp 1-3 theo thời gian giữ), bắn, nổ diện nhỏ | `StoneCannonRun` |
| 4 | `shadow_domain_spread` | Kiếm tối, vòng tím dưới chân, sét tím lan khắp đất/trời, khung ma pháp bao trùm, trời tím | `ShadowDomainRun` |
| 5 | `i_am_atomic` | Giơ kiếm tối, vòng/lục mang/rune, cột năng lượng tím khổng lồ, hố lớn; ảnh hưởng cả người chơi khác | `AtomicRun` |
| 6 | `fuga` | Tụ lửa quanh người; chuột phải: thiên thạch lửa, nổ, hố, phủ tàn tích magma/đá + lửa | `FugaRun` |
| 7 | `block_dominion_throw` | Nhấc khối địa hình bay quanh người; chuột phải: ném về mục tiêu | `BlockThrowRun` |
| 8 | `block_wings_flight` | Cánh khối đất/cỏ/lá, bay 60s; chuột phải: lướt; chuột trái: hạ cánh | `BlockWingsRun` |
| 9 | `sword_rain` | Vòm kiếm vàng, mưa kiếm dồn dập, cuối chiêu cột kiếm vàng giữa khu vực | `SwordRainRun` |
| 10 | `heavenly_judgment` | 4 pha: tia + vòng xanh ngọc -> thực thể có cánh -> nhiều vòng + mưa tia sáng -> thu hồi | `HeavenlyRun` |
| 11 | `chrono_stasis_cage` | Tông xám/tối, đóng băng AI mục tiêu, nhốt trong khối lập phương viền sáng | `ChronoStasisRun` |
| 12 | `the_thirteenth_hour` | Nhốt + bầu trời đồng hồ La Mã/bánh răng, vỡ khung, chớp sáng, diệt mục tiêu, đồng hồ trước đầu | `ThirteenthHourRun` |
| 13 | `hollow_purple` | Chuột phải = ĐỎ (đẩy), chuột trái = XANH (hút), bấm cả hai liên tiếp = TÍM xoá đường hầm (video 5597) | `HollowPurpleRun` |
| 14 | `terra_restore` | Chiêu phục hồi: dựng lại địa hình mọi chiêu đã phá | `RestoreRun` |

Hollow Purple và Restoration không có trong file mô tả 12 chiêu nhưng được giữ lại (video 5597 và tiện ích dựng lại địa hình).

## Cấu hình `config.yml`
* **Bật/tắt từng chiêu:** `skills.<tên>.enabled: false`.
* **Sát thương:** `skills.<tên>.damage`, `*-radius`; nhân toàn cục bằng `settings.damage-multiplier`.
* **Phá block:** tắt hẳn bằng `settings.allow-block-damage: false`, hoặc từng chiêu `terrain-damage: false`. Tốc độ: `settings.max-blocks-per-tick` (mặc định 800).
* **Khôi phục địa hình:** mặc định chỉ dựng lại khi dùng chiêu Restoration. `settings.restore-terrain-after-seconds: N` (N > 0) tự dựng lại sau N giây; hoặc `skills.<tên>.auto-restore: true`.
* **Người chơi khác:** `skills.<tên>.affect-players` (đã đặt `true` cho mọi chiêu mới); `false` = chỉ đánh quái.
* **Chống lag:** `settings.performance-mode: true` giảm ~50% Display/hạt và tắt chớp màn hình. Giới hạn cứng: `max-displays-per-run`, `max-displays-total`. `settings.screen-flash: false` tắt riêng chớp/đổi màu toàn màn hình.
* Vùng bảo vệ: `settings.protection-mode` (off | chunk | block), danh sách `blacklist-materials`.

## An toàn & dọn dẹp
Mọi Display/khối bay thuộc một phiên chiêu (`Scope`) và bị xoá khi chiêu kết thúc, bị huỷ, người chơi thoát/chết/đổi world, hoặc plugin tắt. Mob bị đóng băng được trả lại AI. `/godwand cleanup` xoá Display kẹt, `/godwand stats` xem số lượng, `/godwand selftest` chạy thử từng chiêu và kiểm rò rỉ.

## Lệnh
`/godwand give|reload|cast <chiêu>|cancel|stats|cleanup|selftest|restore|history`

## Resource pack & data pack
* `godwand-resourcepack.zip`: vòng chọn 14 ô + overlay (dựng bằng `generate_assets.py`). Bật `wheel.use-glyphs: true` khi đã cài.
* `godwand_test-datapack.zip`: `/function godwand:kit`, `/function godwand:give/<chiêu>`, `give/all`, `arena`, `dummies`, `cleanup`, `help`.

## Lưu ý
* Kiếm dùng `ItemDisplay` (item vanilla `GOLDEN_SWORD`, `NETHERITE_SWORD`, `CLOCK`), không cần mod client.
* Chưa có bản build thật nào được chạy thử: nếu GitHub Actions báo lỗi biên dịch, gửi log để sửa tiếp.

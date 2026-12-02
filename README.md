# God Wand — Paper 26.2 / Java 25

Plugin tái hiện God Wand (Spatial Path, Stone Cannon, Earth Drill, Singularity, Supernova, I am Atomic) với
`BlockDisplay`/`TextDisplay`/`Particle`/`Sound`, hàng đợi block chống lag, snapshot khôi phục địa hình,
resource pack (model gậy + vòng chọn + overlay) và hook PacketEvents tuỳ chọn.

> **Trạng thái kiểm tra (nói thẳng):** môi trường tạo mã không có mạng nên **chưa build với Paper API và chưa chạy trên server thật**.
> Đã làm được: kiểm tra cú pháp bằng `javac` (không còn lỗi cú pháp, chỉ còn lỗi "thiếu symbol" do thiếu thư viện),
> unit-test logic hàng đợi block (`BlockQueue`: đúng thứ tự FIFO, không vượt `max-blocks-per-tick`, `flush` xả hết),
> kiểm tra JSON/YAML và giới hạn 32 768 block của lệnh `fill` trong data pack.
> Phần còn lại do **`/godwand selftest`** kiểm tra giúp bạn trên server (mục 9).
> Lần build đầu: `./gradlew build`, chỉnh `paperApiVersion` trong `gradle.properties` và các wrapper trong `PacketEventsFx` nếu tên API lệch.

## 1. Cấu trúc dự án
```
build.gradle.kts / settings.gradle.kts / gradle.properties   (Java 25, Paper API, PacketEvents compileOnly)
src/main/resources/{plugin.yml, config.yml}
src/main/java/dev/godwand/
  GodWandPlugin, Settings(record)
  command/GodWandCommand            /godwand give|reload|cast <skill>|cancel
  listener/WandListener             F = vòng chọn, chuột phải = dùng, Shift+RC = đổi nhanh, chuột trái = huỷ
  wand/{SkillId, WandItem, WheelManager}   PDC: skill đang chọn, cooldown từng skill, charge; vòng chọn
  core/
    SkillManager   1 vòng lặp/tick cho mọi kỹ năng + BlockQueue toàn cục
    BlockQueue     job sửa block, giới hạn settings.max-blocks-per-tick
    TerrainEditor  carve/place/restore, snapshot BlockData, blacklist, bedrock/tile-entity, protection
    Protection     BlockBreakEvent giả theo chunk (hoặc từng block) để tôn trọng WorldGuard/claim
    Scope, Fx, Piece, Swarm, Util   Display có trần số lượng, beam, khối bay, hạt
  skill/  SkillRun (sealed) + 6 Run + Vortex (hút khối xoáy dùng chung)
  packet/ PacketFx (interface), BukkitFx (fallback), PacketEventsFx (tuỳ chọn)
resourcepack/   assets/godwand/{items,models,font,textures} + generate_assets.py
```

## 2. Build & cài đặt
File `.zip` là **mã nguồn**, không phải plugin. Plugin là file `.jar` phải được biên dịch từ mã nguồn.
**Cách dễ nhất (không cần cài gì):** tạo repo GitHub, tải toàn bộ thư mục này lên (giữ nguyên `.github/workflows/build.yml`),
vào tab *Actions* → *Build GodWand jar* → chạy xong tải artifact `GodWand-jar` (bên trong là file `.jar`).
**Hoặc trên máy bạn:** cài JDK 25 + Gradle 9.1+, mở terminal trong thư mục dự án và chạy `gradle build`.
```
./gradlew build            # -> build/libs/GodWand-1.0.0.jar
```
Bỏ jar vào `plugins/`. PacketEvents (tuỳ chọn) cài thêm như plugin. Lấy gậy: `/godwand give`.

## 3. Điều khiển
| Thao tác | Tác dụng |
|---|---|
| **F** (đổi tay) khi cầm gậy | mở vòng chọn; xoay camera hoặc cuộn chuột để chọn ô; F / chuột phải xác nhận; chuột trái huỷ |
| **Chuột phải** | dùng kỹ năng đang chọn |
| **Shift + chuột phải** | chuyển nhanh sang kỹ năng kế tiếp |
| **Chuột trái** | dừng kỹ năng / huỷ vòng chọn |
| Chuột phải khi đang sạc | *Stone Cannon*: bắn ở cấp hiện tại · *Supernova*: nổ sớm (≥ `min-release-fraction`) · *I am Atomic*: **thả** cột sáng · *Spatial Path*: tắt |

Spigot/Paper không báo "giữ chuột phải" đáng tin cậy với vật phẩm không có animation, nên các kỹ năng sạc dùng
mô hình **bấm để bắt đầu → tự sạc → bấm lần nữa để thả** (Supernova tự nổ sau `charge-ticks` ≈ 7 s).

## 4. Đối chiếu video → mã
| Cảnh trong video | Triển khai |
|---|---|
| Vòng chọn 7 ô, tên kỹ năng ở tâm | `WheelManager` + glyph `-` (font `godwand:wheel`); không có pack → actionbar |
| **Spatial Path** – gió xoắn xanh lơ, đồi bị xẻ, bệ qua khoảng trống | `SpatialPathRun`: 2 dải xoắn CLOUD/END_ROD, đục hầm theo hướng nhìn, cầu kính xanh, khối văng; hoàn trả dần phía sau |
| **Stone Cannon** | `StoneCannonRun`: gom đá quanh người (quỹ đạo) → nén thành đạn xoay → bắn `speed` block/tick xuyên cây/đất (`pierce-blocks`) → nổ tạo hố |
| **Earth Drill** – khối bay lên thành mũi khoan, lao xuống, hố xoáy đỏ/đen | `EarthDrillRun`: LIFT → SPIN → DIVE → impact; hố hình phễu phủ NETHERRACK/BLACKSTONE/MAGMA theo xoắn ốc |
| **Singularity** – lõi tím/xanh hút khối & sinh vật, rồi dựng lại | `SingularityRun` + `Vortex`; hồi phục bằng `restoreAll` theo batch/tick (từ thấp lên cao) |
| **Supernova** – ~7 s sạc, hố đen viền hồng, xoáy hút, siêu nổ | `SupernovaRun`: lõi 3 khối quay + viền hồng + đĩa bồi tụ, trời tối (`setPlayerTime`), sóng xung kích, hố mở từ tâm ra |
| **I am Atomic** – vòng tím, tia đất/trời, cột sáng, hình chóp, lưới tia | `AtomicRun`: CAST (2 vòng ngược chiều + rune + tia + cột) → HOLD → CLIMAX (cột 9 block + chóp 10 tia + hố) → AFTER (lưới 32 tia + vòng đồng tâm bám địa hình, cột tan dần) |

*Block Dominion* nay đã được làm ở v1.2 (xem bên dưới);
thêm kỹ năng = thêm 1 giá trị vào `SkillId`, 1 lớp trong `permits` của `SkillRun`, 1 dòng `SkillFactory`, 1 ô glyph.

## 5. Chống lag & an toàn
* Mọi sửa block đi qua `BlockQueue` (`max-blocks-per-tick`, mặc định 500, dùng chung toàn server). Hố lớn (Supernova/Atomic ~30-40k block) mở dần ra ngoài trong vài giây.
* Snapshot `BlockData` gốc trong `TerrainEditor`; `restoreAll` xếp từ thấp lên cao. `terrain-damage: false` ⇒ chế độ chỉ-hiệu-ứng. `restore-terrain: false` ⇒ phá vĩnh viễn.
* Display: trần `max-displays-per-run` / `max-displays-total`; `Scope` xoá sạch khi kỹ năng kết thúc, người chơi thoát/chết/đổi world, hoặc plugin tắt. Display `setPersistent(false)`.
* Tắt plugin: `restore-on-disable` chạy hết hàng đợi khôi phục ngay. **Giới hạn:** nếu server *crash*, snapshot (đang ở RAM) bị mất — nên bật `restore-terrain` kèm backup thế giới; có thể mở rộng bằng cách ghi snapshot ra file.
* Không đụng bedrock, tile entity (rương, bảng…), `blacklist-materials`, chunk chưa nạp; hỏi plugin bảo vệ (`protection-mode`).
* `affect-players: false` mặc định: không gây sát thương/hút người chơi khác.

## 6. Resource pack
```
resourcepack/
  pack.mcmeta                                  <- chỉnh pack_format đúng phiên bản client (xem wiki Minecraft)
  assets/godwand/
    items/god_wand.json                        item model definition (1.21.4+), trỏ godwand:item/god_wand
    models/item/god_wand.json                  thân + vòng cổ + lõi ngọc + halo (light_emission 15 = ngọc phát sáng)
    font/wheel.json                            bitmap font: - = vòng chọn (ô i sáng), - = overlay 4 độ đậm
    textures/item/god_wand.png                 16x16
    textures/font/wheel_0..5.png, overlay_0..3.png
  generate_assets.py                           sinh lại PNG (Pillow); thay bằng art của bạn
```
Kích hoạt: zip thư mục `resourcepack/` (file `pack.mcmeta` ở gốc zip), host lên URL, tính SHA-1, rồi đặt trong `config.yml`:
```yaml
wand: { item-model: "godwand:god_wand" }
wheel: { use-glyphs: true }
resource-pack: { enabled: true, url: "https://…/godwand.zip", sha1: "…", required: false }
```
Tinh chỉnh vòng chọn: `ascent`/`height` trong `font/wheel.json` (tiêu đề bị phóng ×4: tăng `height` → vòng to hơn, đổi `ascent` → dịch lên/xuống).
Mở rộng thêm: glyph tên/biểu tượng khác trong cùng font, `shader`/core shader cho hiệu ứng toàn màn hình, model 3D cho từng giai đoạn
(đổi `item_model` hoặc dùng `range_dispatch` theo `custom_model_data` để gậy sáng hơn khi `charge` tăng — plugin đã ghi `charge` vào PDC).

## 7. Tích hợp PacketEvents (tuỳ chọn)
* `PacketFx` là điểm cắm: `shake`, `fov`, `resetFov`, `tint`. Không có PacketEvents → `BukkitFx` (rung bằng `sendHurtAnimation`, tint bằng title glyph).
* Có PacketEvents (`softdepend`) → `PacketEventsFx` gửi gói trực tiếp: `WrapperPlayServerHurtAnimation` (rung camera, không qua sự kiện Bukkit) và `WrapperPlayServerPlayerAbilities` (FOV punch cho vụ nổ). Chỉ thay đổi hiển thị client, không đổi trạng thái Paper.
* Cách nâng cấp tiếp (không bắt buộc): 
  1. **Display ảo theo gói tin**: thay `Fx.beam`/`Swarm` bằng `WrapperPlayServerSpawnEntity` + `EntityMetadata` (BlockDisplay) gửi riêng cho người ở gần ⇒ 0 entity thật trên server, hiệu ứng có thể dày gấp nhiều lần (cần giữ `Scope`-tương đương để huỷ gói khi kết thúc).
  2. **Khoá camera trong vòng chọn**: huỷ gói `PLAYER_ROTATION` đến từ client khi `WheelManager.isOpen` và tự tính con trỏ từ delta yaw/pitch.
  3. **Tint thật** bằng `WrapperPlayServerWorldBorder*`/overlay thay vì title glyph.
* Khi nâng version PacketEvents, kiểm tra lại tên/chữ ký wrapper trong `PacketEventsFx` (đây là chỗ duy nhất phụ thuộc).

## 7b. Cập nhật lớn (v1.1)
* **Restoration (kỹ năng thứ 7, riêng):** mọi kỹ năng phá hoại giờ KHÔNG tự lấp lại. Địa hình bị đổi được lưu vào lịch sử của từng người
  (`TerrainHistory`, tối đa `history-max-blocks`), và chỉ được dựng lại khi dùng chiêu **Restoration**: sóng xanh lục nở từ chân bạn,
  khối đất rơi xuống lấp hố/hầm/miệng núi lửa theo batch/tick, thực thể bị kẹt trong block được đẩy ra. `/godwand history` xem số block đang chờ,
  `/godwand restore` dựng lại tức thì (không hiệu ứng). Muốn kiểu cũ: `auto-restore: true` trong từng kỹ năng. Tắt plugin vẫn khôi phục hết (`restore-on-disable`).
* **Spatial Path hết chôn người:** không còn lấp hầm phía sau; thêm cơ chế cứu hộ `unbury` (kẹt trong block thì dịch lên chỗ trống), vòng gió xuyên hầm (`RingFx`), sát thương gió.
* **Stone Cannon 3 cấp gồng + lơ lửng:** chuột phải để bắt đầu gồng, người chơi bay lên và LƠ LỬNG (`LEVITATION` biên độ 255 = giữ nguyên độ cao; nếu server/phiên bản của bạn không giữ được độ cao thì tắt bằng `hover: false`).
  Lv1 (25 tick) → Lv2 (60) → Lv3 (100): thêm đá quỹ đạo, vòng sóng, màu lửa; chuột phải lần nữa để bắn ở cấp hiện tại (tự bắn sau `max-hold-ticks`). Đạn to hơn, xuyên sâu hơn, sát thương/hố lớn hơn theo cấp (`levels.1-3` trong config).
* **Earth Drill to hơn:** bán kính 9, dài 26, 420 khối (mỗi khối ×1,7), cao 36, hố 11×30, sát thương 150 bán kính 18, thêm sét khi va chạm.
* **I am Atomic làm lại:** cột sáng tròn (3 lăng trụ xoay lệch + lõi trắng), vòng ma pháp 3 lớp + lục mang + rune, **3 quỹ đạo electron** như nguyên tử quay quanh cột, chóp 12 tia, vòng sóng dâng dọc cột, hố 36×16, sát thương **600** bán kính 80.
* **Singularity:** thêm 2 quỹ đạo tím/xanh quay quanh lõi; sát thương 20/giây + 120 khi sụp.
* **Supernova:** giữ nguyên.
* `settings.damage-multiplier` nhân sát thương mọi kỹ năng để chỉnh nhanh. `max-blocks-per-tick` mặc định 800.

## 8. Hiệu ứng (bản làm đẹp)
* **Shockwave** dùng chung (`core/Shockwave`): vòng sóng nở ra bằng 40 beam, mỏng dần rồi tan — dùng ở mọi vụ nổ/va chạm (Stone Cannon, Earth Drill, Singularity, Supernova ×3 vòng, Atomic ×3 vòng + 6 tia sét).
* **Hạt chuyển màu** (`Fx.dustT`) và **tia sét gấp khúc** (`Fx.bolt`): Singularity (tím→xanh), Supernova (hồng→trắng, sét từ lõi xuống đất, vết nứt hồng trên mặt đất), Atomic (xoắn ốc hạt quanh cột sáng + sét), Earth Drill (vết nứt cam đỏ + xoắn ốc mũi khoan), Stone Cannon (vệt xoắn quanh đạn), Spatial Path (2 cung gió cyan sau lưng + gợn sóng dưới chân).
* Mọi Display được gắn tag `godwand_fx` để dọn khẩn cấp (`/godwand cleanup` hoặc data pack).

## 9. Kiểm tra ổn định trên server của bạn
Chạy trong arena (data pack bên dưới dựng sẵn) với quyền OP:
```
/function godwand:arena
/godwand selftest        # chạy lần lượt 11 kỹ năng, mất ~1-3 phút
/godwand stats           # kỹ năng đang chạy, Display, job chờ, block khoá, mspt
```
`selftest` báo cho từng kỹ năng: số tick, mspt trung bình/lớn nhất, **Display rò rỉ (phải 0)**, **số block còn khác trước khi chạy
(phải 0 khi restore bật)**, hàng đợi đã xả hết, số block còn bị khoá. `[LỖI]` kèm lý do nếu quá thời gian hoặc có rò rỉ.
Nếu mspt cao: giảm `max-blocks-per-tick`, `max-displays-per-run`, `crater-radius`, `pull-radius`.
Cơ chế an toàn bổ sung: khoá block toàn cục (2 kỹ năng không thể cùng sửa 1 block ⇒ không snapshot sai), tự dọn cỏ/hoa phía trên block bị xoá
(không lơ lửng, và được hồi lại khi khôi phục), `restore-on-disable`.

## 10. Data pack test (`datapack/godwand_test`)
Chép thư mục `godwand_test` (hoặc file zip) vào `world/datapacks/`, rồi `/reload` (hoặc `/datapack enable`).
`pack.mcmeta` đang để `pack_format: 88` — chỉnh theo phiên bản thật nếu game cảnh báo (data pack vẫn dùng được).
| Lệnh | Tác dụng |
|---|---|
| `/function godwand:kit` | creative, ban ngày, hiệu ứng bất tử cơ bản, nhận 6 gậy |
| `/function godwand:give` | nhận 1 gậy (Spatial Path) |
| `/function godwand:give/<skill>` | gậy chọn sẵn kỹ năng: `spatial_path`, `stone_cannon`, `earth_drill`, `singularity`, `supernova`, `i_am_atomic`, `all` |
| `/function godwand:arena` | dựng sân 61×61: 2 đồi, tường đá dày + tường obsidian (hướng bắc), hố sâu để thử cầu (hướng nam), cây, rương/thùng/bedrock (phải được bảo vệ), zombie bù nhìn |
| `/function godwand:dummies` | thêm bù nhìn |
| `/function godwand:cleanup` | xoá Display kẹt (`godwand_fx`) và bù nhìn |
| `/function godwand:clear_arena` | xoá sạch vùng arena |
Gậy từ data pack ghi sẵn `PublicBukkitValues` (`godwand:wand`, `godwand:skill`, `godwand:charge`) nên plugin nhận ngay như gậy `/godwand give`.
**Arena ghi đè địa hình trong vùng 61×61 — dùng world thử nghiệm.**

## 11. Cấu hình
Xem `config.yml` — mỗi kỹ năng có `enabled`, `cooldown-seconds`, `terrain-damage`, `restore-terrain`, bán kính/thời lượng/sát thương.
Gợi ý hiệu năng: server yếu → `max-blocks-per-tick: 200`, `max-displays-per-run: 250`, giảm `crater-radius`.

## v1.2 – 4 chiêu mới + làm lại I am Atomic

| Chiêu | Video | Cách dùng | Class |
|---|---|---|---|
| **Sword Rain** | 5512, 5517 | Chọn chiêu → vòng kiếm vàng khổng lồ lơ lửng trên đầu → **chuột phải** thả mưa kiếm xuống điểm đang nhìn. **Shift** hoặc chuột trái để dừng. | `SwordRainRun` |
| **Block Dominion** | 5513, 5517 | Cánh dựng từ khối đất/cỏ/lá, **bay** tối đa 60s. Chuột phải: lướt tới (gây sát thương). Chuột trái: hạ cánh. | `BlockWingsRun` |
| **Silent Gate** | 5514, 5518 | Cổng ma pháp xanh ngọc trên trời (3 vòng + lục mang + cột sáng). **Chuột phải** ra lệnh → bắn mưa tia sáng 15s xuống vòng tròn dưới đất (vòng này bám theo chỗ bạn nhìn). | `SilentGateRun` |
| **Hollow Purple** | 5519 | Cầu xanh (Lapse) + cầu đỏ (Reversal) hai bên → hợp nhất thành cầu tím + sét → **chuột phải** "RELEASED!" bắn cầu tím xoá đường hầm bán kính 9, dài 150 block. | `HollowPurpleRun` |

**I am Atomic (video 5520) làm lại:** giờ **ảnh hưởng cả người chơi khác** (`affect-players: true` riêng của chiêu, không cần bật toàn cục):
* lúc gồng: người khác trong 70 block bị hút nhẹ vào tâm, phát sáng, tối màn hình, bị sét nhắm vào từng người;
* lúc thả: sát thương 600 (nhân `damage-multiplier`), hất tung, mù + choáng + chậm, thông báo trong chat, sét đánh liên tục vào mọi người trong bán kính;
* hiệu ứng mới: chữ **I AM → ATOMIC** nổi trên đầu, xoắn ốc END_ROD quanh cột, vòng ngoài thứ 4 có vạch chia 72 nấc, 36 tia mặt đất, vòng "vương miện" nghiêng quay trên đỉnh cột.

Cả 4 chiêu mới cũng có `affect-players: true` trong config; muốn chỉ đánh quái, đổi thành `false`.
Địa hình bị phá bởi chiêu mới được lưu lại để chiêu **Restoration** dựng lại. Resource pack + data pack đã có 11 ô/11 lệnh `give`.
Lưu ý: kiếm dùng **ItemDisplay** (GOLDEN_SWORD) nên cần client nhìn thấy item bình thường; chiêu bay đặt tạm `SLOW_FALLING` 10s khi hạ cánh để khỏi chết do rơi.

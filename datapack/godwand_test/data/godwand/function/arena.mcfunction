# Dựng sân test 61x61 quanh người chạy lệnh. CẢNH BÁO: ghi đè địa hình trong vùng này - dùng ở world thử nghiệm (superflat) là tốt nhất.
fill ~-30 ~-14 ~-30 ~30 ~-7 ~30 minecraft:stone
fill ~-30 ~-6 ~-30 ~30 ~-2 ~30 minecraft:dirt
fill ~-30 ~-1 ~-30 ~30 ~-1 ~30 minecraft:grass_block
fill ~-30 ~0 ~-30 ~30 ~6 ~30 minecraft:air
fill ~-30 ~7 ~-30 ~30 ~14 ~30 minecraft:air
# đồi A (+x,+z) và đồi B (-x,+z)
fill ~8 ~0 ~8 ~20 ~1 ~20 minecraft:dirt
fill ~8 ~2 ~8 ~20 ~2 ~20 minecraft:grass_block
fill ~10 ~3 ~10 ~18 ~4 ~18 minecraft:dirt
fill ~10 ~5 ~10 ~18 ~5 ~18 minecraft:grass_block
fill ~12 ~6 ~12 ~16 ~7 ~16 minecraft:dirt
fill ~12 ~8 ~12 ~16 ~8 ~16 minecraft:grass_block
fill ~-22 ~0 ~6 ~-10 ~1 ~18 minecraft:dirt
fill ~-22 ~2 ~6 ~-10 ~2 ~18 minecraft:grass_block
fill ~-20 ~3 ~8 ~-12 ~4 ~16 minecraft:dirt
fill ~-20 ~5 ~8 ~-12 ~5 ~16 minecraft:grass_block
# tường đá dày (phía -z, hướng bắc) để thử Spatial Path / Stone Cannon xuyên
fill ~-5 ~0 ~-22 ~5 ~6 ~-14 minecraft:stone_bricks
# tường obsidian (Stone Cannon phải nổ khi gặp)
fill ~-3 ~0 ~-27 ~3 ~5 ~-27 minecraft:obsidian
# hố sâu để thử cầu (phía +z)
fill ~-5 ~-6 ~20 ~5 ~-1 ~26 minecraft:air
# vật thể phải được BẢO VỆ: rương, bedrock, spawner
setblock ~-8 ~ ~-4 minecraft:chest{Items:[{Slot:0b,id:"minecraft:diamond",count:1}]}
setblock ~-6 ~ ~-4 minecraft:bedrock
setblock ~-4 ~ ~-4 minecraft:barrel
# cây (cỏ/lá/gỗ)
execute positioned ~4 ~ ~6 run function godwand:arena_tree
execute positioned ~-4 ~ ~8 run function godwand:arena_tree
execute positioned ~22 ~ ~-6 run function godwand:arena_tree
execute positioned ~-24 ~ ~-8 run function godwand:arena_tree
execute positioned ~12 ~ ~-20 run function godwand:arena_tree
execute positioned ~-14 ~ ~-22 run function godwand:arena_tree
function godwand:dummies
tellraw @s {text:"[GodWand] Arena sẵn sàng (61x61). Hướng bắc có tường đá + obsidian, hướng nam có hố để thử cầu, đồi ở hai bên.",color:"light_purple"}
tellraw @s {text:"Gợi ý: /function godwand:kit  rồi  /godwand selftest",color:"gray"}

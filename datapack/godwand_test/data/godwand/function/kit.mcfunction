gamemode creative @s
time set noon
weather clear
effect give @s minecraft:night_vision infinite 0 true
effect give @s minecraft:saturation infinite 0 true
effect give @s minecraft:resistance infinite 4 true
effect give @s minecraft:fire_resistance infinite 0 true
function godwand:give/all
tellraw @s {text:"[GodWand] Kit test: creative + bất tử cơ bản + 6 gậy. Dùng /function godwand:arena để dựng sân thử.",color:"light_purple"}

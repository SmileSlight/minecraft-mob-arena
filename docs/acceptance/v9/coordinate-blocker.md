# V9 native scene load blocker

实机actor 10:19:08、observer 10:19:09均由 NativeSceneSchema.primitive→vector 报 Unbounded coordinate。
当前生产JSON确认72处 primitive.rotation[1] 超±720°；没有size/center超界。
首处 `$.skills.ender_dragon.breath.stages.field[0].mesh[21].rotation[1] = 742`。
根因：v9 `_void` 的i×53生成742/795/848°；`_fractures` 的i×41生成738/779/820°。
最小修复：两处作者角度取mod360，三角函数等价，不改变几何、尺寸、预算或Java校验。builder补每个primitive.rotation与Java一致的±720°检查，避免把rotation误按世界坐标单位校验。
回归：旧生产scene现被builder明确拒绝：ender_dragon.breath.v9-ender_dragon-breath-substantial-material.mesh[21].rotation: degree angle exceeds runtime bounds: 742。新权威catalog在内存重建通过，逐primitive超界0；未生产生成、编译、启动或hash。

|精确生产路径|值|
|---|---|
|`$.skills.ender_dragon.breath.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.ender_dragon.breath.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.ender_dragon.breath.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.ender_dragon.cloud.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.ender_dragon.cloud.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.ender_dragon.cloud.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.ender_dragon.seam.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.ender_dragon.seam.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.ender_dragon.seam.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.ender_dragon.seam.stages.field[1].mesh[21].rotation[1]`|742|
|`$.skills.ender_dragon.seam.stages.field[1].mesh[23].rotation[1]`|795|
|`$.skills.ender_dragon.seam.stages.field[1].mesh[24].rotation[1]`|848|
|`$.skills.enderman.court.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.enderman.court.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.enderman.court.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.iron_golem.poppy.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.iron_golem.poppy.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.iron_golem.poppy.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.iron_golem.repair.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.iron_golem.repair.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.iron_golem.repair.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.iron_golem.uppercut.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.iron_golem.uppercut.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.iron_golem.uppercut.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.iron_golem.watch.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.iron_golem.watch.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.iron_golem.watch.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.mutant_zombie.carrion.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.mutant_zombie.carrion.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.mutant_zombie.carrion.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.mutant_zombie.rend.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.mutant_zombie.rend.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.mutant_zombie.rend.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.ravager.poppy.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.ravager.poppy.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.ravager.poppy.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.ravager.uppercut.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.ravager.uppercut.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.ravager.uppercut.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.ravager.watch.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.ravager.watch.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.ravager.watch.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.silverfish.fault.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.silverfish.fault.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.silverfish.fault.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.silverfish.gnaw.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.silverfish.gnaw.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.silverfish.gnaw.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.silverfish.masonry.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.silverfish.masonry.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.silverfish.masonry.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.skeleton_horse_rider.sentence.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.skeleton_horse_rider.sentence.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.skeleton_horse_rider.sentence.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.warden.listen.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.warden.listen.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.warden.listen.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.warden.sonic.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.warden.sonic.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.warden.sonic.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.warden.tap.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.warden.tap.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.warden.tap.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.wither.storm.stages.field[0].mesh[21].rotation[1]`|742|
|`$.skills.wither.storm.stages.field[0].mesh[23].rotation[1]`|795|
|`$.skills.wither.storm.stages.field[0].mesh[24].rotation[1]`|848|
|`$.skills.zombie.carrion.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.zombie.carrion.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.zombie.carrion.stages.field[0].mesh[61].rotation[1]`|820|
|`$.skills.zombie.rend.stages.field[0].mesh[55].rotation[1]`|738|
|`$.skills.zombie.rend.stages.field[0].mesh[58].rotation[1]`|779|
|`$.skills.zombie.rend.stages.field[0].mesh[61].rotation[1]`|820|

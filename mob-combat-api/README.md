# 战斗接口

这里定义战斗单位、职业与技能槽位、伤害阶段、生命周期、事件和碰撞查询等接口及值类型。代码由 [Fabric 工程](../fullmod/build.gradle) 直接编译，平台相关的实体和网络处理放在 `fullmod`。

接口实现见[战斗引擎](../mob-combat-engine/README.md)。改动后进入 `fullmod` 运行 `./gradlew test clientClasses`，Windows 使用 `.\gradlew.bat`。

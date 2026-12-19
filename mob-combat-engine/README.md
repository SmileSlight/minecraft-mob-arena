# 战斗引擎

本目录实现[战斗接口](../mob-combat-api/README.md)中的伤害结算、护盾与资源、技能时钟、职业成长、事件和虚拟弹道。Fabric 会把这里的 Java 源码编入同一个模组。

引擎回归测试位于 `src/test/java`，由 [Fabric 的 Gradle 工程](../fullmod/README.md) 统一运行。进入 `fullmod` 后执行 `./gradlew test`，Windows 使用 `.\gradlew.bat test`。

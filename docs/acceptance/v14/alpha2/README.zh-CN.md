# 人机房开局即结算修复 · 0.14.0-alpha.2

2026-12-19 · Minecraft Java 1.21.11 · Fabric · Java 21 · 战斗协议 v9

[双端 JAR](https://github.com/SmileSlight/minecraft-mob-arena/blob/84abbc537a527b693f7b542af04d1dfaa51a6d04/fullmod/dist/mobarena-0.14.0-alpha.2.jar) · [客户端 MRPACK](https://github.com/SmileSlight/minecraft-mob-arena/blob/84abbc537a527b693f7b542af04d1dfaa51a6d04/fullmod/dist/MobArena-Fabric-0.14.0-alpha.2.mrpack) · [实测记录](checks.json) · [52 名英雄](../../v12/skills.zh-CN.md)

## 为什么会出现 0 分 0 秒

存档计分板保留了上一局的 9 名 AI。新房间沿用同一地图槽，为避免占用旧队名而新建队伍，但第一个人机 `AI-1B-Onyx` 仍属于旧队。旧版把计分板记录当作在线冲突，进场中断，玩家看到零时长的结算页。中断的比赛没有发放胜负奖励。

服务端先排除在线玩家和各维度中的实体冲突，再核对固定人机名、旧队归属、阵营与对局队伍规则。只把这次参赛的同名人机转到新队，保留其他成员与原有队伍。自建队伍或其他活动房间占名仍会阻止人机入场。此类异常明确提示开局未成功，不展示胜负或零时长战报。无需删除存档或计分板。

## 回归验证

使用同一份开局前存档备份的独立副本，简单电脑补位，红方打野选择僵尸疣猪兽。使用临时测试账号与静音客户端。

| 场景 | 观察结果 |
| --- | --- |
| alpha.1，保留原计分板 | 锁定符文后立即进入结算，计时 0 秒，复现冲突 |
| alpha.2，保留原计分板 | 1 号房和 2 号房连续开局，两次均有 9 名电脑、计时到 6 秒、Q 进入冷却、主动退出返回浏览页 |
| alpha.2，手动把同名电脑席位放入自建队伍 | 停止开局并显示不计胜负，原队两名成员均保留 |

双端编译、目录校验、98 组共 412 项测试、发行打包通过。[计分板单元测试](../../../../fullmod/src/test/java/dev/mobarena/fullmod/server/MatchTeamsTest.java)涵盖蓝红换边、预留队名、上局使用临时队名、离线成员、其他场地和活动房间保护。本次回归只验证开局与退出，未打完整局。

| 连续第二次正常进入对战 | 冲突时显示独立提示 |
| --- | --- |
| ![第二局](second-game.png) | ![受保护的自建队伍](cancelled.png) |

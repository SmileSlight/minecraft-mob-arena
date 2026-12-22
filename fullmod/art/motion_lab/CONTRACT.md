# 动作审阅工具接口

在仓库根用 Python 运行。脚本在 fullmod/art/motion_lab。主流程输出到 target/motionlab 供审阅，保留正式运行资源。只用本项目已有数据和自绘模型。Python 的 hero 是英文 id 字符串。

## 模型

geometry.build(hero) 返回按以下格式的 dict，坐标维持游戏像素，X 正为角色左手，Y 正向下，Z 负朝前，16 像素为一格。根骨名 root，在脚底 [0,24,0]，模型初态贴地调整由显示端负责。每个子骨的 offset 相对于父骨，rotation 为相对于父骨的静态 XYZ 欧拉角（度），顺序 Rz Ry Rx。所有 boxes 在所属骨骼的局部系。parent 为 None 或字符串。bones 按父骨在前排序。把贴图解析成逐面颜色，透明面可略过。

    {"bones":{"root":{"parent":None,"offset":[0,24,0],"rotation":[0,0,0],"boxes":[]}, ...}}
    box = {"v":[[x,y,z],...8个局部顶点],"c":["#rrggbb"或"#rrggbbaa",...6个面]}
    顶点按二进制顺序 000,001,010,011,100,101,110,111，第一位是 x 上界。
    面的顺序 -X,+X,-Y,+Y,-Z,+Z。四边形外法线顶点序分别 0132,4675,0451,2376,0264,1573。

基础模型函数 geometry.py 按英雄数据装入模型，对原始父节点为 None 的各骨改挂 root 并从 offset 中减去 [0,24,0]。若 hero 为人形（第一批全体，第二批前5名，第三批 vex，以及两名骑手），调用 humanoid.adapt(hero,bones) 原地修改。之后如果是骑手，调用 mounts.adapt(hero,bones) 原地挂载坐骑（从 geometry.raw(hero) 返回的 bones 字典获取坐骑，raw 包含 root，不执行 humanoid 和 mounts）。最后若人形，调用 weapons.equip(hero,bones) 原地挂武器。最后基础模型函数统一拓扑排序。基础模型函数提供 geometry.box(lo,hi,color) 返回单色 box，lo 和 hi 均为[x,y,z]。其他模块均在函数内导入 geometry，避免循环依赖。

## 骨骼

人形 root 下 hips 位于胯部，hips 下 chest（支点在腰部）与 right_leg/left_leg，chest 下 body、head、right_arm/left_arm，臂下 right_forearm/left_forearm，腿下 right_shin/left_shin，前臂下 right_hand/left_hand，手局部原点握把。弓箭为 left_hand 下的 weapon，弓体纵向平行于手臂本地 Z 轴（手臂前伸即绕 X -90 度，弓竖直），弩或近战装备由 right_hand 下的 weapon 承载，弩口朝手臂本地 +Y，近战武器从握把伸向本地 -Z，臂垂下时向前。骑手坐骑顶级骨 mount，坐骑其余骨一律前缀 m_，骑手仍用标准人形骨名。非人形其余均保留 costume_meshes.json 和 costume_expansion 的骨名。

## 动作函数

各 motions/xxx.py 提供 sample(hero, action, t, bones)，返回字典 {骨名: [rx,ry,rz] 或 [rx,ry,rz,x,y,z] 或 [rx,ry,rz,x,y,z,sx,sy,sz]}。action 为 idle,move,attack,q,w,e,r。t 为 0..1，idle 和 move 循环；attack/q/w/e/r 的 t=0 和 t=1 应回到 sample(hero,'idle',0,bones) 的待机姿态，预览中打击点在 t=0.42，实际战斗时间另存为参考数据，未映射至正式对局。所有通道给相对静态姿态的增量，旋转 XYZ 度在静态旋转之后（rest @ delta）；位移在父坐标轴上相加，单位像素，缩放 1 是原大小。bones 是上面最终的骨骼字典，允许查询子骨、offset 和静态角。无需 scipy，可用 math。请按英雄特征、技能数据各自设计，尽量做到自然的转体、重心、延迟、跟随，避免整人平移；返回完整姿态而非仅武器。不要生成样例占位。现有技能在 fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json 的 professions 下，slot 1..4。

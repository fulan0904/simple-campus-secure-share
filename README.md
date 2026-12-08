# 校园学习资料安全共享系统

信息安全专业《Java 语言及网络编程》课程作业，采用 **AI 大模型工程化编程（SDD 规约驱动）** 流程开发。
规约文档见 [`docs/SKILL.md`](docs/SKILL.md)。

## 一、项目简介

普通用户可注册登录（点选式验证码，支持可选的 TOTP 多因子认证）、按「学科-课程-资料类型」分类上传/检索/预览/下载学习资料，对资料进行收藏、点赞、评分、评论；个人中心支持修改个人信息、开启/关闭多因子认证、查看上传记录/收藏列表/下载历史；管理员可审核资料（可填写驳回原因）、管理用户与角色、重置用户 MFA、维护分类体系、查看数据概览和审计日志；未登录用户可浏览资料列表与详情。
系统在身份认证、访问控制、文件安全、数据安全、审计留痕五个维度提供可演示、可测试的安全能力。

## 二、技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 3.5、Spring Security、Spring Data JPA、TOTP（dev.samstevens.totp） |
| 前端 | Thymeleaf、原生 CSS |
| 数据库 | MySQL 8 |
| 构建 | Maven |

## 三、目录结构

```
java/
├── docs/SKILL.md              # SDD 规约 + 测试评测集
├── pom.xml
├── README.md
└── src/main/
    ├── java/com/campus/share/
    │   ├── ShareApplication.java       # 入口
    │   ├── config/                     # 安全配置、数据初始化、全局模型属性
    │   ├── controller/                 # 控制器（登录/注册/首页/文件/个人中心/管理员/验证码）
    │   ├── entity/                     # 实体（User/FileResource/Category/Favorite/LikeRecord/Rating/Comment/DownloadRecord/AuditLog）
    │   ├── repository/                 # 数据访问
    │   ├── security/                   # 用户详情、越权处理、IP工具
    │   └── service/                    # 业务逻辑（文件/分类/互动/用户/审计/验证码）
    └── resources/
        ├── application.yml             # 主配置（含分配IP、数据库）
        ├── templates/                  # Thymeleaf 页面（首页/详情/个人中心/管理后台/分类管理/数据概览等）
        └── static/
            ├── css/                    # 样式
            └── images/                 # 顶部信息栏校徽
```

## 四、安全特性一览

- 密码 BCrypt 加盐哈希存储，禁止明文
- 点选式图片验证码登录：按顺序点击目标汉字，防自动化爆破
- 可选 TOTP 多因子认证（MFA）：密码 + 图形验证码 + 手机验证器动态口令；密钥 AES-GCM 加密存储、同一时间步防重放、失败锁定、一次性恢复码、管理员可重置
- 基于角色访问控制（RBAC）：`/admin/**` 仅 `ROLE_ADMIN` 可访问
- 登录防爆破：连续失败 5 次锁定账号 15 分钟
- 会话安全：Session 超时、退出销毁会话、会话固定攻击防护、单会话限制
- 文件上传安全：扩展名白名单、20MB 大小限制、UUID 重命名、路径穿越防护
- 文件完整性：上传时计算 SHA-256 摘要
- SQL 注入防护：JPA 参数化查询，禁止字符串拼接
- XSS 防护：Thymeleaf 默认转义 + 输入校验
- CSRF 防护：Spring Security CSRF Token
- 审计留痕：登录/上传/下载/删除/审核/编辑资料/修改个人信息/越权访问统一记录
- 审核状态约束：仅已通过审核的资料对外可见/可下载/可预览
- 互动越权防护：收藏/点赞/评分绑定登录用户；评论仅作者或管理员可删
- 数据一致性：删除资料时级联清理全部互动记录，避免外键悬挂

## 五、功能模块

| 模块 | 入口 | 主要功能 |
|---|---|---|
| 资料检索与浏览 | 首页 `/home` | 「学科-课程-资料类型」分类导航（课程随学科联动）、标题/标签/简介模糊搜索、列表展示点赞/收藏/评分/下载次数 |
| 资料上传与审核 | 个人中心 → 我的上传 | 填写标题/学科/课程/类型/简介/标签；上传后为待审核；可编辑、删除自己的资料；驳回原因可见 |
| 资料详情与互动 | 列表点击标题 | 简介、分类、上传者、下载量、平均评分；PDF.js 在线预览 PDF/图片；收藏、点赞、评分、评论与楼中楼回复 |
| 下载 | 首页 / 详情页 | 单个下载自动计数；首页勾选多个资料批量下载为 zip |
| 个人中心 | 左侧栏 → 个人中心 | 四个页签：个人信息（昵称/邮箱可改）、我的上传、我的收藏、下载历史；账号安全页可开启/关闭 TOTP 多因子认证 |
| 管理员后台 | 左侧栏 → 管理后台 | 用户管理（启停/角色调整/重置 MFA）、资料审核（通过/驳回填原因）、分类管理、数据概览、安全日志 |

> 左侧栏与顶部信息栏固定常驻：左侧栏当前页菜单加粗并高亮，个人中心含二级菜单；顶部信息栏显示平台名、用户信息与右上角校徽头像。左侧栏「管理后台」入口与后台「资料审核」卡片标题右侧均显示待审核数量徽标（无待审核时不显示）。

## 六、快速运行

前置要求：JDK 17、Maven 3.6.3+、MySQL 8。（`pom.xml` 中 `java.version=17`，必须使用 JDK 17 编译运行，JDK 25 会导致 class 版本不兼容）

**最简方式（Windows）**：直接双击项目根目录的 `start.bat` 即可启动（脚本内含本机数据库密码，已加入 `.gitignore`，不会上传 GitHub）。启动后浏览器访问 `http://127.0.0.1:8080`。

**手动方式**：数据库密码不写在配置文件里，通过环境变量 `DB_PASSWORD` 提供（避免提交到 GitHub 时泄露）：

```powershell
# PowerShell（Windows）：先设置密码，再启动
$env:DB_PASSWORD="你的MySQL密码"
mvn spring-boot:run
```

```bash
# Linux / macOS
export DB_PASSWORD=你的MySQL密码
mvn spring-boot:run
```

> 若 MySQL 用户名不是 `root`，也可设置 `$env:DB_USERNAME="其他用户名"`（默认 root）。
> 若未设置环境变量，密码为空，MySQL 无密码时才可连接。

浏览器访问 `http://127.0.0.1:8080`（本机）或 `http://<分配IP>:8080`（局域网）。

默认账号（首次启动自动创建）：

| 账号 | 密码 | 角色 |
|---|---|---|
| admin | admin123 | 管理员 |
| user | user123 | 普通用户 |

> 多因子认证（TOTP）为可选功能，默认账号未开启。开启方法：登录后进入「个人中心 → 账号安全（或导航栏账号安全）→ 开始绑定」，用手机上的 Google Authenticator / Microsoft Authenticator 扫码即可。密钥默认加密存于本地 `data/mfa.key`（已被 `.gitignore` 忽略）；如需固定密钥，可在启动前设置环境变量 `MFA_ENCRYPTION_KEY`（Base64 编码的 16/24/32 字节）。

## 七、部署到分配 IP

老师分配的 IP 段为 `172.22.97 ~ 172.22.116`。服务端监听 `0.0.0.0`，外部通过分配给你的具体 IP 访问。

1. 确认本机 IP 在分配段内（命令 `ipconfig`）。
2. 编辑 `src/main/resources/application.yml`，将 `app.public-ip` 改为分配给你的具体 IP。
3. 启动服务后，在同一局域网的另一台机器访问 `http://<你的分配IP>:8080`。
4. Windows 防火墙需放行 8080 端口（或 Java 进程）的入站访问：

```powershell
netsh advfirewall firewall add rule name="campus-share-8080" dir=in action=allow protocol=TCP localport=8080
```

验证监听状态：

```powershell
netstat -ano | findstr :8080
```

> 说明：`server.address=0.0.0.0` 表示监听本机所有网卡，因此无论用 `127.0.0.1` 还是分配 IP 都能访问；不要把 IP 写死到 Java 源码，统一放在 `application.yml`。

## 八、数据库说明

系统使用 MySQL 8。首次启动时通过连接串中的 `createDatabaseIfNotExist=true` 自动创建 `campus_share` 数据库，并由 JPA `ddl-auto: update` 自动建表/加列，无需手动建库或执行 SQL。首次启动还会自动初始化默认账号与基础分类（计算机/数学/英语/物理学、8 门课程、课件/真题/笔记/习题 4 种资料类型），已有数据不会被覆盖。

数据表：`users`、`file_resource`、`category`、`favorite`、`like_record`、`rating`、`comment`、`download_record`、`audit_log`、`mfa_recovery_code`。

`users` 表额外包含 TOTP 相关字段：`mfa_enabled`、`mfa_secret`（AES-GCM 密文）、`mfa_last_used_step`（防重放）、`mfa_failed_attempts`、`mfa_locked_until`；`mfa_recovery_code` 表存储一次性恢复码的 BCrypt 哈希。

数据库连接密码通过环境变量 `DB_PASSWORD` 提供（配置中为 `${DB_PASSWORD:}`，不含明文），详见「六、快速运行」。提交到 GitHub 前无需再改动配置文件，不会泄露密码。

## 九、打包部署（可选）

```bash
mvn clean package
java -jar target/campus-secure-share-1.0.0.jar
```

## 十、演示与截图建议

按以下顺序操作并截图，即可覆盖功能与安全两条线：

1. `ipconfig` 显示分配 IP；浏览器访问 `http://<分配IP>:8080`，注意导航栏常驻顶部、当前页高亮与右上角校徽。
2. 未登录访问首页，查看资料列表（标题/分类/标签/点赞/收藏/评分/下载次数）与「登录下载」按钮。
3. 注册 → 登录（按提示顺序点击验证码汉字）→ 个人中心「我的上传」：选学科后课程下拉框联动，填写标题/分类/简介/标签，一次多选上传多个文件（待审核）。
4. 切换 admin 登录，进入「管理后台」，「资料审核」卡片标题右侧显示待审核数量徽标 → 审核通过资料（或填写原因驳回）。
5. 普通用户下载资料（下载次数 +1、生成下载历史）；首页勾选多个资料批量下载 zip。
6. 资料详情页：在线预览 PDF/图片，收藏、点赞、评分、评论并楼中楼回复。
7. 个人中心四个页签分别查看：个人信息（改昵称/邮箱）、我的上传（编辑/删除）、我的收藏、下载历史。
8. 管理员：用户管理（启停、调整角色）、分类管理（增删改学科/课程/类型）、数据概览、安全日志。
9. 普通用户直接访问 `http://<分配IP>:8080/admin/users` → 403 页面。
10. 登录页不点选或点错验证码 → 提示「验证码错误」；连续 5 次输错密码 → 账号锁定。
11. 上传 `.jsp` 文件或 >20MB 文件 → 被拒绝。
12. 管理员查看「安全日志」，展示 LOGIN_FAILED / ACCESS_DENIED / UPLOAD / DOWNLOAD / REVIEW 等记录。
13. 用户名输入 `' or '1'='1` → 登录失败（参数化查询防护）。
14. 个人中心 → 账号安全 → 开启 TOTP：扫码 → 输入动态码 → 展示一次性恢复码。
15. 退出后重新登录：账号密码 → 图形验证码 → 6 位动态码 → 登录成功。
16. 连续 5 次输错动态码 → MFA 锁定；管理员在用户管理重置该用户 MFA，用户下次登录需重新绑定。

## 十一、验收材料对应关系

- 需求分析 → `docs/SKILL.md` 第 2 节
- 可验收规格 → `docs/SKILL.md` 第 4 节
- 测试与评测集 → `docs/SKILL.md` 第 5 节
- 高风险动作审批点 → `docs/SKILL.md` 第 6 节

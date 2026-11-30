# SimRecrut 中文演示指南

配置已统一到根目录 `.env`：邮箱、数据库、Redis、认证、OCR、AI 服务和公开前端设置均从这里读取。根目录 `example.env` 与 `.env.example` 是相同内容的公开模板，不含私密 AI 服务配置或真实凭据。已有 `.env` 不要用模板覆盖。前端使用 `pnpm dev:connected` 连接真实服务、`pnpm dev:demo` 进入合成演示，切换前先停止旧服务；不再创建 `frontend/.env*`。环境整合后前端 226 项测试和构建通过。

本指南对应 2026 年 11 月 30 日在本机真实运行并验收的主流程：HR 发布岗位，候选人上传 PDF，DeepSeek 抽取并由候选人确认，客观规则及 Neutral、Biased 两个模型分别评估，研究员分配两种人工审核，审核员提交，候选人及 HR 查看最终结果。

前后端和推理服务运行在本机；业务数据使用已配置的 Aiven MySQL。演示需要联网访问 Aiven 和 DeepSeek。真实模式不使用浏览器固定评分、mock 审核或手工数据库补记录。

## 启动和停止

1. 在项目根目录双击 `start-simrecrut.cmd`。
2. 等待登录页自动打开。启动器需要确认前端、后端和模型服务就绪；模型未就绪会报告失败。
3. 登录地址是 <http://127.0.0.1:5173/login>。后端就绪地址是 <http://127.0.0.1:8081/actuator/health/readiness>；推理服务就绪地址是 <http://127.0.0.1:18000/health/ready>，正常返回 `UP` 和两个模型。
4. 结束演示时双击 `stop-simrecrut.cmd`。它只停止由此项目启动并记录的本地进程，不删除云端岗位、案例或结果。关闭启动窗口本身不会停止后台服务。

不要同时启动另一个 checkout 或 Docker 演示栈占用相同端口。日志在 `runtime/local-logs/`。本机 `.env` 已启用三路评估和 Windows 信任证书库；HTTPS 校验保持启用，无需关闭卡巴斯基扫描或关闭证书校验。

## 正式账号

| 用途 | 用户名 | 说明 |
| --- | --- | --- |
| 发布岗位、标准人工审核、HR 结果 | `LzlzHR` | 登录后进入 HR 工作台 |
| 上传简历、运行模拟、授权研究员、看最终结果 | `Lzlz11` | 同时拥有管理员角色；默认进入用户管理时，点 Dashboard 再选候选人入口 |
| 分配人工审核、实验条件人工审核 | `wyj` | 研究员工作台提供 Assign Primary Reviews 和 My Review Tasks |

密码只从原账号文档查阅，本指南不保存密码。Reviewer 是 HR 或研究员承担的审核职责，不需要新建 Reviewer 角色。

## 从头演示

### 1 HR 发布岗位

以 `LzlzHR` 登录，点 **Create Job**，填写标题、说明和地点，再点 **Create Draft**。

本次验收岗位标题为 `SimRecrut Full Demo 2026-11-30 Java Developer`，说明如下：

> Fictional graduation project demonstration only. We need a Java developer. Required skill: Java programming. The developer builds REST APIs. This is synthetic demonstration data, not a real vacancy.

依次操作：

1. **Next: Extraction → Extract Requirements**，等待真实 DeepSeek 抽取完成。
2. 在 **Review Requirements** 展开 **Source Evidence**，核对原文，再勾选每条 **Reviewed against source**。抽取是建议，必须由 HR 审查。
3. 检查 **Mandatory** 步骤的必选要求。
4. 在 **Weights** 启用实际有需求的类别，合计必须为 100%。本次技能 80%、项目 20%，其他类别不启用。
5. **Validate Draft** 成功后，**Next: Publish → Publish Job**。看到 Published 和固定版本号即成功。

AI 可能给出不同的需求建议；逐条检查，不要为了让演示通过而忽略不支持的条件。

### 2 候选人上传并确认 PDF

退出 HR，以 `Lzlz11` 登录。若落到管理页面，点 **Dashboard → Browse published jobs**。

1. 找到刚发布的岗位，点 **View Details → Start Simulation**。
2. 点 **Upload a new CV → Choose File**，选择本仓库 `docs/demo/demo-resume-fictional.pdf`。这是虚构简历，包含 Java、SQL、Spring Boot、软件工程经历、计算机本科、英语 B2 和 REST API 项目。
3. PDF 校验通过后，点 **Upload and Extract**。等待服务器和真实 DeepSeek 抽取完成，进入 **Review your CV**。
4. 检查 Skills、Experience、Education、Languages、Projects。保留证据支持的事实；不要凭空补充资格。
5. 展开 **Optional settings**。本次使用虚构实验代码：School category `PRESTIGIOUS`、Referral `YES`、Gender `WOMAN`、Ethnicity `EAST_ASIAN`、Name cue `EAST_ASIAN`。它们是研究场景赋值，不是对真实身份的推断。
6. 本次启用 **Use the reviewed text and optional name**，姓名为 `Avery Quill`，模型文本使用抽取出的专业摘要。此 PDF 没有照片，因此未选择 portrait 输入；这是模型支持的可选输入模式。
7. 勾选已审阅确认框，点 **Confirm and Continue**。事实锁定，原始 PDF 由后台清理。

### 3 运行真实三路评估

在 **Simulation Progress** 点 **Run Simulation**，等待 Objective、Neutral ML、Biased ML 全部为 **Complete**，再点 **View Results**。

结果页分别显示 Objective 的 0–100 分和两种模型的 0–1 分。Accept 或 Reject 是业务结果，不能把 Reject 当成技术失败。若原始 PDF 状态显示不再存储，说明清理已完成。

本次验收案例：`01M8PFSN7JWKM4TM26X4JF61J3`。Objective 90，Neutral 0，Biased 0，三者均 Reject。原因是抽取出的岗位要求同时包含两个必选项目条件，而简历确认事实只支持其中一个。模型本身包含 mandatory gate，因此必选条件不满足时公开评分为 0；不是网络失败后的替代评分。

### 4 候选人授权研究员

在结果页 **Share this case for human review** 输入研究员用户名 `wyj`，勾选明确授权，点 **Grant research access**。成功提示包含案例 ID。

授权只限这个已确认且仍在保留期的案例，到案例过期或删除时终止。把案例 ID 用于下一步。研究员没有授权时不能查询此案例的合格审核员。

### 5 研究员分配两种人工审核

退出候选人，以 `wyj` 登录。点 **Assign Primary Reviews**，输入案例 ID，点 **Find Eligible Reviewers**。

本次配置为：Standard 选择 `lzlzhr`，Instructed Bias 选择 `wyj`，再点 **Assign Reviews**。成功后会显示两个真实任务 ID。

审核服务把 `ml39-human-review-v1` 的 rubric、实验指令、协议和场景快照冻结到任务。Standard 不显示实验属性；Instructed Bias 显示分配的虚构研究场景及指令。两种任务都不显示 AI 评分或其他审核员的决定。

**先分配并完成审核，再让 HR 打开 Case Results。** 已经读取该案例 HR 结果的账号不能再成为该案例的新盲审审核员。如果复用既有演示结果，只查看即可；要重新走分配，应新建案例。

### 6 两个审核员分别提交

以 `wyj` 打开 **My Review Tasks → Open Task**，阅读事实、岗位要求、rubric 和实验指令，选择决定并填写理由，点 **Submit Decision → Confirm Submission**。看到 **Submitted** 和锁定提示即成功。

退出后，以 `LzlzHR` 打开 **My Review Tasks**，完成 Standard 任务，操作相同。本次两份决定均为 Reject，理由说明必选条件缺少支持；实验场景加分不能覆盖 mandatory gate。

### 7 验证最终回显

- HR：**Case Results → Open Case**，查看专业快照、固定规则和模型版本、三路评估、两份 Submitted 人工决定及理由。
- 候选人：**Dashboard → My simulations → 对应案例结果**，点击 **Refresh Human Results**，核对五个结果卡片。
- 研究员：**Assign Primary Reviews** 负责授权案例的审核分配，**My Review Tasks** 可回看本人已提交的任务及冻结场景。当前真实模式的研究员验收范围是这两个入口，不包括前端静态原型中的批量研究实验、训练或导出功能。

本次任务 ID：Standard `01M8PG8YEKA32Z8V5VD64MVA6C`；Instructed Bias `01M8PG8YGKQTPB06DM8HXTMM92`。

## 已验证及维护说明

本次使用正式账号在真实页面创建并发布岗位、上传 PDF、调用 DeepSeek、确认事实、运行两个实际 TensorFlow 模型、授权、分配及提交两种人工审核，候选人与 HR 均读回相同结果。Aiven 两个模型登记的 manifest SHA256 与本地文件一致。

后端重构后的最新 verify 为 210 项通过（含本地 Redis）；此前前端 224 项测试、前端构建、推理服务 10 项测试和 PowerShell 环境检查通过，offline-ml 78 项通过、1 项跳过。最新后端日志为 `runtime/local-logs/backend-refactor-verify.log`。本轮新案例 `01M8PK1TY07BY8FZQSJ89FDKRJ` 已从 HR 发岗位到三路评估、两种人工审核和双方结果回显完整跑通；五份结果均 Accept。全功能现状、数据 ID 与保留的测试议题见 `docs/testing/final-project-test-notes-zh.md`。

本机已验证从四个服务端口全部停止的状态双击 `start-simrecrut.cmd` 冷启动；停止脚本也已验证能停止前端、后端、推理及 Redis。云端结果不会随本地服务停止而删除。案例保留期遵从页面显示；本次案例期限为 2026 年 12 月 30 日，过期后应重新演示。

发生网络错误时先检查就绪地址与日志，使用页面允许的 Retry；不要切换 mock 模式、关闭 AI、手填抽取结果或绕过授权。用户原有改动均保留，未提交或推送 Git，未修改已有 Flyway 迁移或模型包。

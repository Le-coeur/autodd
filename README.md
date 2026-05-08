# AutoDD — 外呼并发智能调度系统

基于 Spring Boot + MyBatis-Plus 的外呼并发智能调度演示项目。通过实时预测转人工需求，动态调整外呼并发，避免坐席排队拥堵或资源浪费。

## 核心机制

系统周期性（如每 10 秒）采集实时指标，通过以下步骤计算目标并发：

1. **转人工需求比例 D** = 接通率 × 转人工率
2. **延迟补偿**：
   - 需求放大：D' = D × (1 + k × 延迟因子)
   - 效率折减：M = 1 - 延迟因子 / (1 + 延迟因子)
3. **目标并发** = (有效坐席能力 S / D') × M × 外呼比例 α
4. **平滑调整**：每周期上升不超过 10%，下降不超过 20%
5. **多重保护**：
   - 排队 > 0 → 并发 × 0.7
   - 空闲坐席 ≤ 冗余 → 并发 ≤ 当前 × 0.8
   - 成功率 < 60% → 并发 × 0.8

## 技术栈

- Java 11
- Spring Boot 2.7.18
- MyBatis-Plus 3.5.5
- MySQL 8.0
- 前端：原生 HTML + CSS + JavaScript

## 快速启动

### 1. 配置数据库（环境变量）

```bash
export MYSQL_URL="jdbc:mysql://localhost:3306/kdtalk?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf-8"
export MYSQL_USERNAME="your_username"
export MYSQL_PASSWORD="your_password"
```

### 2. 创建表

```sql
CREATE TABLE customer_call (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_id BIGINT NOT NULL,
    state VARCHAR(20),
    begin_time DATETIME,
    ring_time DOUBLE,
    robot_time DOUBLE,
    queue_time DOUBLE,
    talk_time DOUBLE,
    end_time DATETIME
);
```

### 3. 运行

```bash
./mvnw spring-boot:run
```

访问 http://localhost:8080 打开模拟面板。

## 项目结构

```
├── src/main/java/com/example/autodd/
│   ├── api/           # REST API 接口
│   ├── config/        # 配置类（任务参数、客户参数等）
│   ├── control/       # 核心调度逻辑
│   ├── mapper/        # MyBatis-Plus Mapper
│   ├── result/        # 结果返回类
│   ├── test/          # 实体类（Customer）
│   └── util/          # 工具类（随机生成、窗口统计等）
├── src/main/resources/
│   ├── static/index.html   # 前端模拟页面
│   └── mapper/             # MyBatis XML
└── pom.xml
```

## 前端模拟页面

提供可视化参数配置和实时调度日志输出，支持：
- 任务参数配置（并发范围、控制周期、坐席数等）
- 客户数据范围模拟（接通率、振铃时间等）
- 多轮调度结果与详细计算过程展示

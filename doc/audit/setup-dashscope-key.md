# 配置阿里百炼（DashScope）API Key

阿里云百炼大模型平台 = `DashScope`。AI 模块（Spring AI Alibaba + DashScope starter）通过环境变量 `DASHSCOPE_API_KEY` 读取你的 key。

## 1. 获取 API Key

1. 登录阿里云：https://bailian.console.aliyun.com/
2. 左侧"模型广场"开通你要用的模型（推荐：`qwen-plus` / `qwen-max` / `text-embedding-v3`）
3. 右上角头像 → "API-KEY" → 创建/复制 API Key（格式形如 `sk-xxxxxxxxxxxxxxxxxxxxxxxx`）

## 2. 配置位置（按部署模式选）

### 模式 A：本地 docker（当前生产模式）

`.env` 文件（仓库根目录，已 gitignore）：

```bash
# 把 sk-test-key 替换为你刚拿到的真实 key
DASHSCOPE_API_KEY=sk-你的真实key
```

然后重新注入容器 env 并重启：

```bash
# 把新 .env 合并到容器 env 文件
sed -i.bak 's|^DASHSCOPE_API_KEY=.*|DASHSCOPE_API_KEY=sk-你的真实key|' /tmp/app-merged.env

# 重启容器
docker stop masterlife-app && docker rm masterlife-app
docker run -d --name masterlife-app \
  --network upbeat-brattain-b5ca56_masterlife-net --network-alias app \
  --env-file /tmp/app-merged.env -p 8080:8080 --restart unless-stopped \
  pengcheng-admin-batch234:latest

# 验证
curl -sS -H "Authorization: $TOKEN" http://localhost:8080/api/admin/ai/chat/test
```

### 模式 B：本地 mvn 跑（开发态）

`application-dev.yml` 默认读环境变量，所以只需：

```bash
export DASHSCOPE_API_KEY=sk-你的真实key
mvn -pl pengcheng-starter spring-boot:run
```

### 模式 C：生产 docker compose

`docker-compose.yml` 已通过 `.env` 自动注入，只需把 `.env` 里的 `DASHSCOPE_API_KEY` 改成真实值，然后：

```bash
docker compose up -d --force-recreate app
```

## 3. 也建议同时配置的 key

`.env` 里这些跟 AI 相关的也最好填上（可空但相关功能会降级）：

| 变量 | 用途 | 默认 | 建议 |
|---|---|---|---|
| `DASHSCOPE_API_KEY` | 百炼主 key | sk-test-key | **必填真实 key** |
| `SPRING_AI_DASHSCOPE_CHAT_API_KEY` | 聊天单独 key（多 key 隔离用） | 同上回退 | 可不填 |
| `AI_CHAT_MODEL` | 默认聊天模型 | qwen-plus | qwen-plus 或 qwen-max |
| `AI_EMBEDDING_MODEL` | 嵌入模型 | text-embedding-v3 | text-embedding-v3 |
| `ZHIPU_API_KEY` | 智谱 GLM 备用渠道 | 空 | 可填，让 AiFallbackHandler 多一路降级 |

## 4. 验证 AI 真实可用

填好 key 重启后：

```bash
# 端到端测调 AI Chat
TOKEN=$(curl -sS http://localhost:8080/api/auth/captcha | jq -r .data.uuid | xargs -I U \
  bash -c 'echo "$(docker exec masterlife-redis redis-cli -a $REDIS_PASS GET captcha:U)" U' | \
  awk '{print "{\"username\":\"admin\",\"password\":\"admin123\",\"uuid\":\""$2"\",\"code\":\""$1"\"}"}' | \
  curl -sS -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' -d @- | \
  jq -r .data.token)

curl -sS -H "Authorization: $TOKEN" -H 'Content-Type: application/json' \
  -X POST http://localhost:8080/api/admin/ai/chat \
  -d '{"message":"你好，简短回答"}'
```

期望返回真实模型回复（"你好！有什么我可以帮你的"之类），不再是降级"AI 暂时不可用"文案。

## 5. 故障排查

| 现象 | 原因 | 修法 |
|---|---|---|
| `code: 401, message: Invalid api key` | key 错或没开通对应模型 | 控制台开通 `qwen-plus` |
| `code: 429` | 配额超 | 控制台扩容或换 key |
| 仍返回"AI 暂时不可用" | env 没注入容器 | `docker exec masterlife-app env \| grep DASHSCOPE` 验证 |
| `RAG 查询 0 命中` | 向量库未启 | 启 `pgvector` 服务或开 BM25 fallback（默认已开） |

## 6. 合规与成本

- **不要把真实 key 入 git**（.env 已 gitignore）
- 生产环境用 K8s Secret 或阿里云 KMS 注入
- 监控费用：百炼后台"用量统计"页关注 token 消耗
- 设置每日预算告警（100¥ 起步够开发用）

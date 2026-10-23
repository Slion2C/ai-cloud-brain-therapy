# Landing Page

智慧云脑诊疗平台的患者与医生通用入口。页面保留品牌介绍，同时在当前页面内嵌认证表单；登录成功后进入对应的患者端或医生工作站。

## 启动

```bash
cd frontend/landing-page
npm install
npm run dev
# 浏览器打开 http://127.0.0.1:5175/
```

LandingPage 开发服务器将 `/api` 代理到 `http://127.0.0.1:8080` 网关。也可以通过 `VITE_API_BASE_URL` 指定 API 地址。

## 环境变量

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `VITE_API_BASE_URL` | 空字符串 | API 主机或路径前缀；空值使用当前站点 `/api` |
| `VITE_PATIENT_APP_URL` | `/patient` | 患者端地址；本地开发由 `.env.development` 覆盖为 `http://127.0.0.1:5173` |
| `VITE_DOCTOR_APP_URL` | `/doctor` | 医生工作站地址；本地开发由 `.env.development` 覆盖为 `http://127.0.0.1:5174/doctor` |
| `VITE_MOCK_CAPTCHA_CODE` | `123456` | 仅本地 Mock 模式使用的验证码；真实短信模式不会把验证码写入前端 |
| `VITE_USE_MOCK` | `false` | 启用测试或演示 Mock 请求 |

患者登录沿用后端现有验证码凭证校验。验证码服务不可用时，页面会显示错误并提供患者端登录页备用入口；不会绕过认证要求。患者与医生 Token 始终使用独立的本地存储键。

在本地开发中，LandingPage（5175）与患者端（5173）、医生工作站（5174）属于不同源，浏览器不会共享 `localStorage`。登录后点击“继续进入”时，入口页会把已登录会话放入仅用于 loopback 地址的 URL fragment `landing_handoff`；目标应用在路由守卫运行前读取并立即用 `history.replaceState` 清除该 fragment，再写入自己的会话存储。fragment 不会随 HTTP 请求发送，也不会用于生产环境的跨域会话传递。

## 页面结构

- `TheNav`、`HeroSection`：品牌说明和入口锚点。
- `AccessSection`：患者、医生角色卡，以及当前页面内嵌登录和继续进入状态。
- `JourneySection`、`CapabilitiesSection`：产品流程与 AI 辅助能力概览。
- `CtaSection`、`TheFooter`：入口收束、隐私和教学原型声明。

Hero 保持简洁的听诊器背景，真实就诊流程区使用 Three.js 绘制可交互的证据网络视觉层：桌面端加载动态节点和连接线，小屏或减少动态效果时自动使用静态 CSS 流程图，不影响主要入口内容和可访问性。

账号密码登录不发送短信；手机号验证码登录会要求输入真实手机号和收到的验证码。生产环境将验证码服务配置在后端，验证码和 AccessKey 不会进入前端构建产物。

管理端使用独立的 `/admin/` 入口，学生实训账号沿用医生工作站的角色路由。

## 校验

```bash
npm run test
npx vue-tsc --noEmit
npm run build
```

这是教学与辅助决策原型，AI 输出不能替代执业医师的临床判断。

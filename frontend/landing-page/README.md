# Landing Page

AI 智慧云脑诊疗平台对外品牌门户。Vue 3.5 + Vite 5 单页应用,无路由、无 UI 库。

## 启动

```bash
cd frontend/landing-page
npm install
npm run dev
# 浏览器打开 http://localhost:5175/
```

## 端口

- 开发: 5175
- 不与 5173(患者端)/ 5174(医生端)/ 4000(后台)冲突

## 章节结构(6 段叙事)

1. TheNav + HeroSection — 5 秒传达品牌温度
2. TrustMarquee — 教学场景合作
3. JourneySection — 患者旅程(分诊→挂号→就诊→复诊)
4. CapabilitiesSection — 3 大 AI 能力
5. WarmthSection — 品牌温度(24h 复诊 / 用药拦截 / 隐私本地)
6. CtaSection + TheFooter — 行动收束

## 设计原则

- 暖色基底 + 智慧青 ≤10% 辅色
- 不使用任何外部图片/视频
- 不引入 UI 库 / Vue Router
- 教学原型身份显著标注
- 无登录/注册入口

## 文件结构

```
src/
├── views/LandingView.vue        (单页容器)
├── components/                  (9 个章节组件)
├── composables/useReveal.js     (滚动揭示)
└── styles/                      (tokens + global + animations)
```

## 跳转目标

- "进入患者端" → http://localhost:5173
- "进入医生端" → http://localhost:5174
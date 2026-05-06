# 原生 APP 打包流水线方案（uniapp）

> 本方案仅给出可执行的工艺路径，不在批次 4-H 实施。  
> 时间预估：iOS 首次 1～2 人日（含 Apple 开发者帐号），Android 0.5 人日。

## 一、HBuilderX 本地打包步骤

1. 用 HBuilderX 3.99+ 打开 `pengcheng-uniapp/` 工程；
2. `manifest.json` → "App 图标"上传 `static/logo.png`（1024x1024）；
3. `manifest.json` → "App 模块配置"勾选：地理位置(uni-amap)、文件 / 摄像 / 相册、推送（unipush）、扫码（barcode）；
4. `manifest.json` → "App SDK 配置"：微信登录、微信支付、微信分享 / 支付宝支付（生产环境填正式 AppID）；
5. 菜单：发行 → 原生 App-云打包，选 Android 包 → 使用自有证书；
6. iOS 走 "云端打包 - iOS" → 上传 p12 + mobileprovision；
7. 出包后在 `unpackage/release/` 取产物。

## 二、云打包 vs 本地 IDE 对比

| 维度 | DCloud 云打包 | Android Studio | Xcode |
|---|---|---|---|
| 速度 | 5-15 分钟 | 1-3 分钟 | 2-5 分钟 |
| 调试 | 弱 | 强 | 强 |
| 证书 | 上传 | 本地 keystore | 本地 .p12 |
| 适用 | 量产 / CI | 自定义原生模块 | iOS 上架前最后一公里 |
| 推荐 | Android 量产 + iOS 内测 | 原生集成期 | App Store 提交 |

## 三、签名 / 证书

### Android
- 公司 keystore（`pengcheng-release.jks`）放 `~/.android-keys/`，不进 git；
- 别名 `pengcheng`，密码走 1Password；
- versionCode 按 yyMMddHH 累加，versionName 跟 V4.0.x；
- 渠道包：留 1 个主包，渠道字段写 `manifest.json -> app-plus -> distribute -> apkVariants`。

### iOS
- 苹果开发者帐号（公司账号）提前申请；
- Bundle Identifier `com.pengcheng.masterlife`；
- 描述文件区分 dev / adhoc / appstore；
- 推送证书需独立申请（unipush 业务方提供）。

## 四、升级机制

1. **整包热更新**：用 uniapp 自带 `wgt` 资源升级，APP 启动检查 `/api/app/upgrade/check?platform=ios|android&version=`，命中后下载差量包 `applyMP`；
2. **强制升级**：返回 `forceUpgrade=true` 时，进入"必须升级"页面；
3. **审核期不热更**：iOS 上架审核期间禁用热更（合规要求）；
4. **资源签名**：wgt 包用公司私钥签名，启动校验，拒绝未签名包。

## 五、CI 集成（GitHub Actions 探讨）

### 不推荐用 GitHub Actions 直接出 iOS 包：
- macOS runner 贵；
- Apple 证书私钥不能进公共 secrets。

### 推荐路径
1. **Android**：GitHub Actions 自动构建：
   - `actions/setup-node@v4` + uniapp-cli + jdk-17；
   - `npm run build:app-plus` 生成静态资源；
   - 调 DCloud HBuilderX CLI 远程触发云打包，回调拉 apk；
   - 产物上传到 OSS / 蒲公英。

2. **iOS**：
   - 自建 macOS Mini（公司机房），运行 self-hosted runner；
   - 或委托 Bitrise / Codemagic 平台；
   - 工作流：HBuilderX 云打包出 ipa → fastlane 自动上传到 TestFlight。

### 示例工作流（Android）
```yaml
name: build-uniapp-android
on:
  push:
    tags: [ 'v*' ]
jobs:
  build-android:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with: { node-version: '18' }
      - run: cd pengcheng-uniapp && npm ci && npm run verify
      - name: Trigger HBuilderX cloud build
        env:
          DCLOUD_TOKEN: ${{ secrets.DCLOUD_TOKEN }}
        run: node scripts/trigger-cloud-build.js android
      - uses: actions/upload-artifact@v4
        with:
          name: pengcheng-android
          path: pengcheng-uniapp/unpackage/release/apk/*.apk
```

## 六、上线前 checklist
- [ ] HBuilderX 项目通过 `npm run verify`
- [ ] manifest 版本号 ≥ 上次发版
- [ ] 微信 / 支付宝 AppID 切到正式环境
- [ ] 隐私协议已对接（隐私清单 PrivacyInfo.xcprivacy）
- [ ] 360 / 安全检测扫描无高危
- [ ] 灰度名单（先内部 → 销售员 → 全量）

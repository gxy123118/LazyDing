# LazyDing

钉钉远程/定时极速打卡助手（基于 AutoDing 重构而来，包名 `com.gxy.bingtalk`，应用名 BingTalk）。

通过极光推送 SDK 实现网络指令下发：一台闲置 Android 手机放在公司作为打卡机，另一台手机作为控制端发送指令，即可远程打开钉钉完成极速打卡，打卡结果通过邮件通知。

## 功能

- **远程打卡**：控制端推送指令 → 打卡机亮屏解锁 → 自动打开钉钉 → 极速打卡 → 邮件通知
- **定时打卡**：设置上班/下班时间，到点自动打开钉钉（支持自动续排下一个工作日）
- **状态查询**：远程获取打卡机电量、锁屏、型号等状态
- **屏幕截图**：远程截取打卡机屏幕并发送到邮箱
- **打卡记录**：自动监听打卡通知，本地保存打卡历史，支持导出

## 使用前提

- 两台 Android 手机（打卡机 + 控制端），均安装本应用
- 打卡机需保持联网；建议常插电并保持亮屏（开发者选项 → 充电时不锁定屏幕）
- 打卡机取消锁屏密码/指纹/手势（否则熄屏无法唤醒解锁）
- 钉钉内设置上下班均为"极速打卡"，并保持登录状态
- 配置 QQ 邮箱授权码用于发送打卡通知（仅支持 QQ 邮箱 SMTP）

## 打卡机配置清单

1. 开启**通知栏监听**（设置页会自动引导）
2. 开启**无障碍服务**（远程启钉基础辅助服务）
3. 允许**后台弹出界面/悬浮窗**（部分机型需手动授权，否则熄屏收不到指令时无法拉起钉钉）
4. 加入**电池优化白名单**（防止进程被杀）
5. 开启**通知权限**（Android 13+）
6. 配置**收件邮箱**

## 构建

```bash
# 1. 准备本机私有配置（不入库）：
#    在项目根目录创建 keystore.properties：
#    storeFile=../sxwdsoft.jks
#    storePassword=xxx
#    keyAlias=xxx
#    keyPassword=xxx
#    masterSecret=<极光推送 Master Secret>

# 2. 构建 Release APK
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

## 说明

- 极光推送服务端密钥（masterSecret）通过 `keystore.properties` 注入 `BuildConfig`，不随源码公开；请到[极光开发者后台](https://www.jiguang.cn)为包名 `com.gxy.bingtalk` 创建应用并配置 AppKey
- 打卡机与控制端需在同一极光应用下，通过打卡机的 registration ID 定向推送
- 定时打卡依赖应用进程存活，若进程被系统回收会失效，建议配合上述保活配置使用

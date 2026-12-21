# 不错的数独 · Android

这是独立的 Android 原生应用。工程使用 Java 和系统控件，运行时不需要网络、账号或第三方服务。支持 Android 8.0 及以上。

## 开始一局

在首页选择简单、中等、困难或专家。第一次开局时可以在练习格里试用手势。选好棋盘上的空格后，轻点数字填入，上滑切换候选，右滑划掉候选，左滑擦去笔记。键角的小字表示该数字还剩几次。填错时棋盘会提示，可以继续修改。

每步都留下一个检查点。点击右上角的书签可以预览、命名或回到旧步骤，继续落笔时会保留另一条分支。对局和统计只保存在本机，卸载或清除数据会丢失存档。安卓版与鸿蒙版没有存档同步。

首版支持经典 9×9 数独，使用 75 道基础题和等价变换。不含鸿蒙版的其他尺寸、变体和手表界面。

## 构建

请克隆整个仓库，Android Studio 打开其中的 `android` 目录。工程引用了仓库里 `entry/src/main/resources/rawfile` 下的 Source Serif 4 字体及其许可证。使用 JDK 17、Android SDK 35 和项目自带的 Gradle Wrapper。

```sh
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

调试包使用 `io.oranix.sudoku.debug`，正式包使用 `io.oranix.sudoku`。调试签名可能因构建环境而变化，覆盖安装需要相同签名。工程不含发布密钥，`:app:assembleRelease` 输出未签名包。

## 验证

GitHub Actions 运行单元测试、检查调试包签名，再在 Android 15 模拟器上开局、输入候选、旋转、强制停止并重开，最后检查存档和各个页面。构建产物包括调试 APK、测试结果和模拟器截图。

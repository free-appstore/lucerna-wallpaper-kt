# =============================================================================
# Lucerna 桌面版 ProGuard 规则（release 包）
#
# 打包时由 Compose 插件调用 ProGuard 7.8，参数见
#   lucerna-app/build.gradle.kts -> compose.desktop.application.buildTypes.release.proguard
#
# Compose 插件会自动带上两份通用规则，这里不重复：
#   1. root-config.pro：keep 住 main class（com.lucerna.app.MainKt 的 main 方法）
#   2. default-compose-desktop-rules.pro：Kotlin / Skiko / Compose / 协程 /
#      kotlinx.serialization 的基础规则
#
# 本文件只补充「项目自己用到、通用规则覆盖不到」的部分：
#   - JNA：macOS AppKit / CoreGraphics / AVFoundation 与 Windows user32
#   - Room 3：用 Class.forName 找生成的 LucernaDatabase_Impl
#   - sqlite-bundled：JNI 按类名 + 方法名绑定
#   - MediaMP：mpv 后端的 JNI native 方法、JNI 回调、ServiceLoader 工厂
#   - 按 Enum.name 持久化的枚举、@Serializable 模型
#   - Coil 3 的 ServiceLoader 注册表
#   - 与优化器有关的坑：Kotlin 多文件类会被错误地「特化返回类型」
# 少数关键规则（skiko / 协程调度器等）和通用规则重复，是为了把原因写在旁边。
# =============================================================================

# -----------------------------------------------------------------------------
# 基础属性
# -----------------------------------------------------------------------------

# 运行时注解必须留着：kotlinx.serialization 的 @Serializable / @SerialName、
# JNA 的 @Structure.FieldOrder，以及下面 -if @Serializable 规则都靠它。
-keepattributes *Annotation*,AnnotationDefault

# 泛型签名 / 内部类信息：Kotlin 编译器生成的代码、序列化与 Compose 少数路径会读。
-keepattributes Signature,InnerClasses,EnclosingMethod

# 保留行号方便定位 release 崩溃；源文件名统一替换，不泄露源码目录结构。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 应用入口（插件已经加过一次，这里显式写一遍，避免以后换 mainClass 时漏掉）。
-keep class com.lucerna.app.MainKt {
    public static void main(java.lang.String[]);
}

# -----------------------------------------------------------------------------
# JNA：macOS 的 objc_msgSend 桥、CoreGraphics/AVFoundation，Windows 的 user32
# -----------------------------------------------------------------------------
# JNA 全靠反射工作：
#   - Native.load(名字, 接口) 生成动态代理，接口方法名就是 native 函数名；
#   - Structure 子类按「字段顺序 + @FieldOrder」计算内存布局；
#   - Native 从 /com/sun/jna/<平台>/libjnidispatch.* 解压 native 库，路径由
#     Native 类所在的包名拼出来。
# 一旦 com.sun.jna 的包名被改，解压路径就和 jar 里的资源对不上，
# 表现为 NativeLibrary 初始化失败 → 壁纸层退化成普通全屏窗口（之前踩过）。
# 整个包保持原样：体积换稳定，JNA 本身也不大。
-keep class com.sun.jna.** { *; }

# 所有 JNA 接口（包括 jna-platform 里的 Advapi32 等，以及我们自己的）：
# Native.load 生成的代理靠接口方法名映射 native 函数。
-keep class * implements com.sun.jna.Library { *; }

# Windows 壁纸：SystemParametersInfoW / WallpaperStyle 注册表。
# 这个接口是 WallpaperBackends 里的 private 嵌套接口，单独点名 keep。
-keep interface com.lucerna.app.platform.WindowsWallpaperBackend$WinUser32 { *; }

# JNA Structure：CMTime(Value) / CMTimeRange(Value) / CGSize / CGRect。
# 字段名和 @FieldOrder 决定结构体布局，字段必须原样保留（@JvmField 的 public 字段）。
-keep class * extends com.sun.jna.Structure { *; }
-keepclassmembers class * extends com.sun.jna.Structure {
    <fields>;
}

# -----------------------------------------------------------------------------
# Room 3 + sqlite-bundled
# -----------------------------------------------------------------------------
# Room 用 Class.forName(<数据库类的 canonicalName>_Impl) 反射创建实现类
# （androidx.room3.util.KClassUtil#findAndInstantiateDatabaseImpl），
# 所以 LucernaDatabase 和 LucernaDatabase_Impl 的名字必须原样保留、且保持一致。
# 官方 room.pro 只 keep <init>()，这里把生成的实现和实体一起留住，
# 避免 DAO 实现里的成员在裁剪阶段被当成不可达删除。
-keep class * extends androidx.room3.RoomDatabase { <init>(); }
-keep class com.lucerna.db.LucernaDatabase { *; }
-keep class com.lucerna.db.*_Impl { *; }
-keep class com.lucerna.db.*Entity { *; }

# sqlite-bundled 的 native 库（osx_arm64/libsqliteJni.dylib 等）在 JNI_OnLoad 里
# 按类名注册/查找 native 方法：方法名或类名被改就直接绑定失败。
-keepclasseswithmembers class androidx.sqlite.driver.bundled.** {
    native <methods>;
}

# 原生层还会 FindClass 这个异常类型再 ThrowNew。
-keep class androidx.sqlite.SQLiteException { *; }

# -----------------------------------------------------------------------------
# MediaMP（mpv 后端）：视频缩略图、预览播放、桌面视频壁纸
# -----------------------------------------------------------------------------
# libmediampv 用 JNI 名字绑定类与方法（Java_org_openani_mediamp_mpv_MPVHandleKt_nMake ...），
# native 方法所在类和方法名都不能改。
-keepclasseswithmembernames,includedescriptorclasses class org.openani.mediamp.** {
    native <methods>;
}
-keep class org.openani.mediamp.mpv.MPVHandle* { *; }

# 原生层按类名找这些回调接口 / 工具类，并按方法名回调：
#   EventListener.onEvent / onStartFile / onEndFile / onPropertyChange(...)
#   RenderUpdateListener.onRenderUpdate
#   MPVLogKt.onNativeLog
#   SeekableInput.read / seekTo / close / getSize / getPosition / getBytesRemaining
-keep interface org.openani.mediamp.mpv.EventListener { *; }
-keep interface org.openani.mediamp.mpv.RenderUpdateListener { *; }
-keep class org.openani.mediamp.mpv.MPVLogKt { *; }
-keep interface org.openani.mediamp.io.SeekableInput { *; }

# ServiceLoader 的两条「服务接口」名字也必须保留：
#   ServiceLoader 按 <服务接口的二进制名> 去找 META-INF/services/<名字> 这个资源文件。
#   实现类名字保住了、但接口名被改成 org.openani.mediamp.h 之类的话，
#   资源路径（META-INF/services/org.openani.mediamp.MediampPlayerFactory）就对不上，
#   结果是 ServiceLoader 一个实现都找不到：
#   「No MediampPlayerFactory implementation found on the classpath」→ 视频预览黑屏。
-keep interface org.openani.mediamp.MediampPlayerFactory { *; }
-keep interface org.openani.mediamp.compose.MediampPlayerSurfaceProvider { *; }

# META-INF/services 里按全限定名实例化（MediampPlayerFactoryLoader.first()）。
-keep class org.openani.mediamp.mpv.MpvMediampPlayerFactory { *; }
-keep class org.openani.mediamp.mpv.compose.MpvMediampPlayerSurfaceProvider { *; }

# Skiko 的反射目标在 default-compose-desktop-rules.pro 里已经整包 keep，这里再写一遍
# 是为了让「为什么不能去掉 skiko 的 keep」有据可查：
#   MediaMP 的 Metal 零拷贝路径要反射 SkiaLayer 的内部 getter
#   （旧 skiko 的 getRedrawer$skiko，skiko 0.156 起是 getFrameDriver$<module>，
#   lucerna-media 里的兼容垫片两种都支持）以及渲染器里的 adapter / context 字段；
#   方法名、字段名被混淆的话视频预览会黑屏（拿不到渲染器就退回 CPU 回读）。
-keep class org.jetbrains.skia.** { *; }
-keep class org.jetbrains.skiko.** { *; }

# -----------------------------------------------------------------------------
# Coil 3：列表 / 预览缩略图
# -----------------------------------------------------------------------------
# coil-core 自带 shrinker 规则放在 jar 的 META-INF/proguard 里，
# 普通 ProGuard（非 AGP/R8）不会自动读取，这里照抄一份。
# 解码器与 fetcher 通过 ServiceLoader 注册，被裁掉会变成「图片一直加载不出来」。
-keep class coil3.util.DecoderServiceLoaderTarget { *; }
-keep class coil3.util.FetcherServiceLoaderTarget { *; }
-keep class coil3.util.ServiceLoaderComponentRegistry { *; }
-keep class * implements coil3.util.DecoderServiceLoaderTarget { *; }
-keep class * implements coil3.util.FetcherServiceLoaderTarget { *; }
-keep class * extends coil3.target.GenericViewTarget { *; }
-dontwarn coil3.PlatformContext

# -----------------------------------------------------------------------------
# 枚举：数据库里存的是 Enum.name
# -----------------------------------------------------------------------------
# lucerna-db 的 Mappers 用 enumValueOf<T>(value) 读回
# currentSource / language / appearance / trayIconStyle / type ...
# LucernaState 也拿 Language.ZH.name 当持久化 ID。
# 常量名一旦被混淆，老用户数据库里的设置就全部读不出来了。
-keep enum com.lucerna.** { *; }

# -----------------------------------------------------------------------------
# kotlinx.serialization
# -----------------------------------------------------------------------------
# 序列化模型：settings.json / library.json 迁移、lucerna.db 里的 JSON、
# 以及给屏保插件写的 saver.json（SaverConfig）。
# 通用规则在 Compose 默认规则里，这里把我们自己的模型和生成的 $$serializer
# 明确留下，保证 Companion.serializer() 与 descriptor 不会被优化掉。
-keep @kotlinx.serialization.Serializable class com.lucerna.** { *; }
-keep class com.lucerna.**$$serializer { *; }
-keepclassmembers class com.lucerna.** {
    *** Companion;
}
-keepclasseswithmembers class com.lucerna.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# -----------------------------------------------------------------------------
# ServiceLoader
# -----------------------------------------------------------------------------
# 协程的默认调度器：Swing / AWT 线程上的 Main dispatcher（Compose Desktop 必需）。
# Compose 默认规则里已有，重复一条避免以后换版本时丢失。
-keep class kotlinx.coroutines.swing.SwingDispatcherFactory { *; }

# -----------------------------------------------------------------------------
# 明确的告警豁免（这些引用在当前 JDK / 桌面运行时里本来就不可达）
# -----------------------------------------------------------------------------
-dontwarn android.**
-dontwarn com.jetbrains.**
-dontwarn org.jetbrains.skiko.swing.**
-dontwarn java.lang.instrument.**
-dontwarn sun.misc.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontnote org.openani.mediamp.**
-dontnote coil3.**

# -----------------------------------------------------------------------------
# Kotlin 多文件类（@JvmMultifileClass）
# -----------------------------------------------------------------------------
# ProGuard 的 method/specialization/returntype 优化会把
#   okio.Okio.buffer(Source): BufferedSource
# 内联并「特化」成返回 RealBufferedSource，却把 Kotlin 生成的
#   checkcast BufferedSource
# 留在原地，产出校验不过的字节码：
#   java.lang.VerifyError: Bad return type
#   实测表现：Coil 的图片请求全部失败（AsyncImage 吞掉异常，界面上就是黑块）。
# 把多文件类拆出来的实现类 keep 住（仍允许裁剪成员、允许混淆），
# 优化器就不会再把这些方法内联 / 改返回类型。
# 两种命名都要覆盖：Kotlin 2.x 是 Okio__OkioKt，老版本是 OkioKt__OkioKt。
-keep,allowshrinking,allowobfuscation class **Kt__* { *; }
-keep,allowshrinking,allowobfuscation class **__*Kt { *; }

# -----------------------------------------------------------------------------
# 优化强度
# -----------------------------------------------------------------------------
# 默认只有 1 轮优化；3 轮足够把 Compose / Kotlin 生成的内联代码收干净，
# 又不会让打包时间失控。
-optimizationpasses 3

# 允许优化器在需要时放宽访问限制（跨类内联、删除空方法都依赖它）。
# keep 掉的类 / 字段 / 方法不会被改访问权限。
-allowaccessmodification

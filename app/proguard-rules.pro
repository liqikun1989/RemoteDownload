# ============================================================
# 项目混淆规则（release 开启 isMinifyEnabled 时生效）
# ============================================================

# ---------- 通用基础规则 ----------

# 保留行号信息，方便定位线上崩溃堆栈；同时把源文件名统一改成 SourceFile
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 保留泛型签名、注解、内部类等元数据（Kotlin 反射 / 各库运行时依赖）
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# 枚举的 values() / valueOf()，部分库会通过反射调用
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---------- 第三方库 ----------

# 以下库自带 consumer ProGuard 规则（打包时会自动生效），无需在此重复配置：
#   - androidx.*（core / appcompat / lifecycle / activity / fragment / compose / savedstate 等）
#   - androidx.media3.*（exoplayer / ui / common 等，含 PlayerView 反射用到的构造器）
#   - com.google.android.material
#   - org.jetbrains.kotlin:kotlin-reflect（Ktor 依赖，保留 Metadata 与反射所需元数据）
#   - com.github.DylanCaiCoding.Longan（自带 proguard.txt，内容为空，本身无需额外规则）
#   - io.ktor:ktor-utils（jar 内 META-INF/proguard/ktor.pro，保留 AtomicFU volatile 字段）

# Ktor Server（3.x）：
# 1) 通过 ServiceLoader 加载 ApplicationEngineFactory / ConfigLoader，需要保留实现类名
-keep class * implements io.ktor.server.engine.ApplicationEngineFactory { *; }
-keep class * implements io.ktor.server.config.ConfigLoader { *; }

# Ktor 的 IDE 调试器检测用到了 Android 上不存在的 java.lang.management，忽略缺失警告
-dontwarn java.lang.management.**

# 以下库经检查不含反射 / 动态类名访问，无需额外 keep 规则：
#   - com.google.zxing:core（纯 Java 编解码计算）
#   - com.guolindev.permissionx（Fragment 构造器已由 androidx.fragment 的 consumer 规则保留）
#   - io.coil-kt:coil / coil-compose / coil-video（2.7.0 无反射，可正常混淆）

# Retrofit
-keep class com.cw.remote.download.app.**.AppVersionInfo { *; }

# kotlinx.serialization：保留配置模型
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class com.family.videotel.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.family.videotel.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 微信节点描述与自动化相关类名（排查用）
-keep class com.family.videotel.wechat.WeChatNodes { *; }

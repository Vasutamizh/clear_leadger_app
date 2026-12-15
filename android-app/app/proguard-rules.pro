# Preserve Room entities & Gson models during R8 release minification
-keep class com.clearledger.app.data.entity.** { *; }
-keep class com.clearledger.app.model.** { *; }
-keep class com.clearledger.app.util.DataExchangeService$LedgerBackup { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod

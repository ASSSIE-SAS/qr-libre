# The extension API is loaded through ServiceLoader, so R8 full mode must keep
# the interfaces, DTOs and implementing classes reachable by the host.
-keep interface co.asssie.qrlibre.ext.QrLibreExtension { *; }
-keep interface co.asssie.qrlibre.ext.ReceiptExtensionHost { *; }
-keep class co.asssie.qrlibre.ext.ExtensionDisclosure { *; }
-keep class co.asssie.qrlibre.ext.ReceiptEntryLabels { *; }
-keep class co.asssie.qrlibre.ext.ReceiptAlert { *; }
-keep class co.asssie.qrlibre.ext.ReceiptHttpResponse { *; }
-keep class * implements co.asssie.qrlibre.ext.QrLibreExtension { *; }
-keep class * implements co.asssie.qrlibre.ext.ReceiptExtensionHost { *; }

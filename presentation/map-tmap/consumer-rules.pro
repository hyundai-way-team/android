# TMAP 지도 SDK 는 네이티브 코드(libvsmsdk_jni.so)가 클래스와 메서드를 이름으로 찾는다. 앱을 줄일 때(minify) 이름을 바꾸지 않게 둔다
-keep class com.skt.tmap.** { *; }
-keep class vsm.route.** { *; }
-keep class com.google.flatbuffers.** { *; }

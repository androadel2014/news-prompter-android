# News Prompter release shrinking rules.
# Firebase, CameraX and WorkManager ship their own consumer rules.
# The app stores data with org.json (no reflection), so few extra rules are needed.

-keepattributes Signature, *Annotation*, SourceFile, LineNumberTable

# Workers are created by class name from WorkManager's database.
-keep class com.andrewmetry.newsprompter.upload.UploadWorker { <init>(...); }

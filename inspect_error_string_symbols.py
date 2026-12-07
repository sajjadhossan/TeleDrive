import subprocess

res = subprocess.run(['nm', '-D', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
if not res.stdout:
    print("nm failed or stripped, trying readelf")
    res = subprocess.run(['readelf', '-s', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
print("Symbols sample:", res.stdout[:500])

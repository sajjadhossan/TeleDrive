import subprocess

res = subprocess.run(['grep', '-b', '-o', 'Initialization parameters are needed', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
print("Grep offset:", res.stdout)

import subprocess

res = subprocess.run(['strings', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
for line in res.stdout.splitlines():
    if 'Initialization parameters are needed' in line or 'setTdlibParameters' in line:
        print("SO match:", line)

import subprocess

res = subprocess.run(['strings', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
lines = res.stdout.splitlines()
for i, line in enumerate(lines):
    if 'Initialization parameters are needed' in line:
        print("At line:", i)
        for j in range(max(0, i-5), min(len(lines), i+6)):
            print(f"[{j}] {lines[j]}")

import subprocess

res = subprocess.run(['strings', '-a', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
lines = res.stdout.splitlines()
for i, line in enumerate(lines):
    if 'Initialization parameters are needed' in line:
        for j in range(i, min(len(lines), i+30)):
            if '::' in lines[j] or 'void' in lines[j] or 'Status' in lines[j] or 'on_' in lines[j]:
                print(f"After [{j}]: {lines[j]}")
        break

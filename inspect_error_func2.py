import subprocess

res = subprocess.run(['strings', '-a', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
lines = res.stdout.splitlines()
for i, line in enumerate(lines):
    if 'Initialization parameters are needed' in line:
        print("MATCH at line", i)
        for j in range(max(0, i-50), i):
            if '::' in lines[j] or 'void' in lines[j] or 'Status' in lines[j]:
                print(f"Candidate caller [{j}]: {lines[j]}")
        break

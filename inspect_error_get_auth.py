import subprocess

res = subprocess.run(['strings', '-a', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
lines = res.stdout.splitlines()
matches = [i for i, line in enumerate(lines) if 'GetAuthorizationState' in line or 'getAuthorizationState' in line]
print("Matches for GetAuthorizationState:", matches)
for m in matches:
    print(f"Match [{m}]: {lines[m]}")

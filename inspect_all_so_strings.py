import subprocess

res = subprocess.run(['strings', '-a', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/src/main/jniLibs/arm64-v8a/libtdjni.so'], capture_output=True, text=True)
lines = res.stdout.splitlines()
matches = [l for l in lines if 'set_parameters' in l.lower() or 'settdlibparameters' in l.lower()]
print("Matching lines count:", len(matches))
print(matches[:15])

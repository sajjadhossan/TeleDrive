import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in z.namelist():
        data = z.read(name)
        if b'Initialization parameters are needed' in data or b'setTdlibParameters' in data:
            print("Found in:", name)

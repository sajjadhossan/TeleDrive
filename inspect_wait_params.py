import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in z.namelist():
        if 'WaitTdlibParameters' in name:
            data = z.read(name)
            # Find int value of CONSTRUCTOR
            # In class file format, after field name CONSTRUCTOR and descriptor I
            idx = data.find(b'CONSTRUCTOR')
            print(name, "CONSTRUCTOR offset:", idx)

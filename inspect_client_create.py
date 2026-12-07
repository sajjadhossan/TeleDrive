import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    data = z.read('org/drinkless/tdlib/Client.class')
    # search for constructor invocations or methods
    # Look for ResultHandler
    pos = 0
    while True:
        idx = data.find(b'create', pos)
        if idx == -1:
            break
        print("Found create at:", idx, data[idx:idx+40])
        pos = idx + 1

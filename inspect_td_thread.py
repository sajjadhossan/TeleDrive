import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    data = z.read('org/drinkless/tdlib/Client$ResponseReceiver.class')
    # search for run() method in bytecode
    idx = data.find(b'run')
    print("Found run in ResponseReceiver at:", idx)

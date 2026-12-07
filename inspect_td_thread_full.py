import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    data = z.read('org/drinkless/tdlib/Client$ResponseReceiver.class')
    # search all strings
    strings = []
    cur = []
    for b in data:
        if 32 <= b <= 126:
            cur.append(chr(b))
        else:
            if len(cur) >= 3:
                strings.append("".join(cur))
            cur = []
    print("ResponseReceiver strings:", strings)

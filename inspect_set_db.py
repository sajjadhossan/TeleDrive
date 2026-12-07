import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in ['org/drinkless/tdlib/TdApi$SetDatabaseEncryptionKey.class', 'org/drinkless/tdlib/TdApi$CheckDatabaseEncryptionKey.class']:
        if name in z.namelist():
            data = z.read(name)
            strings = []
            cur = []
            for b in data:
                if 32 <= b <= 126:
                    cur.append(chr(b))
                else:
                    if len(cur) >= 4:
                        strings.append("".join(cur))
                    cur = []
            print(name, "-->", strings)
        else:
            print("Not found:", name)

import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in z.namelist():
        if 'AuthorizationState' in name and not '$' in name.split('/')[-1].replace('AuthorizationState', '', 1):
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
            print(name.split('/')[-1], "-->", [s for s in strings if 'CONSTRUCTOR' in s or 'Wait' in s or 'Ready' in s])

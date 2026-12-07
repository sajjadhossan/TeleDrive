import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in z.namelist():
        if 'CheckDatabaseEncryptionKey' in name or 'SetDatabaseEncryptionKey' in name:
            print("DB KEY:", name)

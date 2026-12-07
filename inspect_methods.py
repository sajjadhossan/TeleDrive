import subprocess

res = subprocess.run(['javap', '-cp', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'org.drinkless.tdlib.TdApi$SetTdlibParameters'], capture_output=True, text=True)
print(res.stdout[:500])

res2 = subprocess.run(['javap', '-cp', '/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'org.drinkless.tdlib.TdApi$CheckDatabaseEncryptionKey'], capture_output=True, text=True)
print("CheckDatabaseEncryptionKey:", res2.stdout[:500])

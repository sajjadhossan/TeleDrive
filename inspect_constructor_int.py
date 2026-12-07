import zipfile, struct

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in [
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitTdlibParameters.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPhoneNumber.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitCode.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPassword.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateReady.class',
        'org/drinkless/tdlib/TdApi$UpdateAuthorizationState.class'
    ]:
        data = z.read(name)
        idx = data.find(b'getConstructor')
        # getConstructor returns CONSTRUCTOR (iconst or ldc)
        # in bytecode: ireturn is 0xAC
        idx_ret = data.find(b'\xac', idx)
        code_bytes = data[idx_ret-5:idx_ret]
        print(name.split('$')[-1].replace('.class', ''), "code:", code_bytes.hex())

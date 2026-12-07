import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in [
        'org/drinkless/tdlib/TdApi$SetTdlibParameters.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitTdlibParameters.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPhoneNumber.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitCode.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPassword.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateReady.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateClosed.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateLoggingOut.class'
    ]:
        data = z.read(name)
        # Parse CONSTRUCTOR int value from bytecode
        # In java class file, ConstantValue for int CONSTRUCTOR is stored in constant pool
        print(name.split('$')[-1].replace('.class', ''))

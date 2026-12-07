import zipfile

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in [
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitCode.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitEmailAddress.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitEmailCode.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitOtherDeviceConfirmation.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPassword.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPhoneNumber.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitRegistration.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitTdlibParameters.class'
    ]:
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
        short_name = name.split('$')[-1].replace('.class', '')
        print(f"=== {short_name} ===")
        print([s for s in strings if not s.startswith('org/drinkless') and s not in ['Code', 'InnerClasses', 'ConstantValue', 'Signature']])

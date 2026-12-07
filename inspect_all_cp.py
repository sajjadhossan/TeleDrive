import zipfile, struct

with zipfile.ZipFile('/data/user/0/ai.antigem/files/home/projects/telefy-cloud/app/libs/tdlib.jar', 'r') as z:
    for name in [
        'org/drinkless/tdlib/TdApi$UpdateAuthorizationState.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitTdlibParameters.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPhoneNumber.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitCode.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateWaitPassword.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateReady.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateLoggingOut.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateClosing.class',
        'org/drinkless/tdlib/TdApi$AuthorizationStateClosed.class'
    ]:
        data = z.read(name)
        magic, minor, major, cp_count = struct.unpack('>IHHH', data[:10])
        offset = 10
        cp = [None] * cp_count
        i = 1
        while i < cp_count:
            tag = data[offset]
            offset += 1
            if tag == 1: # Utf8
                length, = struct.unpack('>H', data[offset:offset+2])
                offset += 2
                val = data[offset:offset+length].decode('utf-8', errors='replace')
                offset += length
                cp[i] = val
            elif tag == 3: # Integer
                val, = struct.unpack('>i', data[offset:offset+4])
                offset += 4
                cp[i] = val
            elif tag in (7, 8): # Class, String
                offset += 2
                cp[i] = "ref"
            elif tag in (9, 10, 11, 12): # Ref
                offset += 4
                cp[i] = "ref"
            elif tag in (5, 6): # Long, Double
                offset += 8
                cp[i] = "long"
                i += 1
            else:
                pass
            i += 1
        ints = [c for c in cp if isinstance(c, int)]
        print(f"{name.split('$')[-1].replace('.class', '')}: {ints}")

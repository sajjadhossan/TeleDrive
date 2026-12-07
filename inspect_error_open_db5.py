import urllib.request

content = urllib.request.urlopen('https://raw.githubusercontent.com/tdlib/td/master/td/telegram/TdDb.cpp').read().decode('utf-8', errors='ignore')
idx = content.find('TRY_STATUS(mkpath(dir, 0750));')
if idx != -1:
    print(content[idx:idx+600])

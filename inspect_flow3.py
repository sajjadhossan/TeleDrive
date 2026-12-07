import urllib.request

content = urllib.request.urlopen('https://raw.githubusercontent.com/tdlib/td/master/td/telegram/Td.cpp').read().decode('utf-8', errors='ignore')
idx = content.find('Td::init(')
if idx != -1:
    print(content[idx+3000:idx+4500])

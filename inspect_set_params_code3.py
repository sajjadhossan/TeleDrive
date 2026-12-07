import urllib.request

content = urllib.request.urlopen('https://raw.githubusercontent.com/tdlib/td/master/td/telegram/Td.cpp').read().decode('utf-8', errors='ignore')
idx = content.find('Td::get_parameters(')
if idx != -1:
    print(content[idx+1100:idx+2500])

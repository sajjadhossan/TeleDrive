import urllib.request

content = urllib.request.urlopen('https://raw.githubusercontent.com/tdlib/td/master/td/telegram/Td.cpp').read().decode('utf-8', errors='ignore')
idx = content.find('Td::get_parameters(')
if idx != -1:
    print(content[idx:idx+1200])
else:
    idx2 = content.find('Result<std::pair<Parameters, TdDb::Parameters>>')
    print(content[idx2:idx2+1200])

# LocalNetworks (Fabric, Minecraft Java 1.21.11)

## 1. Jar banao (GitHub pe, free)
1. GitHub pe nayi repository banao.
2. Is folder ka saara content upload karo (.github folder bhi; website se na aaye to
   "Add file > Create new file" me `.github/workflows/build.yml` likhke paste karo).
3. Actions tab > build > hara tick aane do > neeche `localnetworks-jar` download karo.
Laal cross aaye to error ka text copy karke Claude ko bhejo.

## 2. Server chalao
`node server/server.js` (port 25599). Door ke dosto ke liye ye kisi VPS pe chalao,
ya apne PC pe chalake router me TCP 25599 forward karo.

## 3. Game
- Fabric Loader + Fabric API (1.21.11) install karo, jar `mods` folder me daalo.
- Game ek baar chalao, `config/localnetworks.txt` me server ka `IP:25599` likho (sab dost same).

## Dhyan rahe
- World ka naam unique hai: jisne pehle share kiya, wahi owner (server ki `names.json` me save).
- Password bina encryption ke jata hai; koi asli password mat use karo.
- Sabke paas genuine Minecraft account aur same version hona chahiye.
- Flag ki jagah country code dikhta hai, jaise [IN], jo PC ki language setting se aata hai.

## Abhi baaki
Mods ko game ke andar se direct install karna, asli flag icons.

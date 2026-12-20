# Global Virtual Workspace (Android)

Real WireGuard VPN (Android VpnService) + integrated browser + custom website launcher. Sirf phone aur GitHub se build hota hai.

## Build (sirf phone se)
1. GitHub repo mein `project.zip` upload karein (Add file > Upload files). Workflow isay khud unpack kar deta hai.
2. Actions tab > "Build APK" run complete hone ka intezar karein (~5-8 min).
3. Run kholein > neeche **Artifacts** > `GlobalVirtualWorkspace-debug-apk` download karein, zip extract karke APK install karein (Unknown sources allow karna hoga).
4. Aglay changes: koi bhi file GitHub mobile website se edit karein, commit karte hi APK dobara build hogi.

## Pehli dafa istemal
1. App kholein > **Network Control** > **+ Add server** > apni WireGuard config paste karein, country code likhein (US, GB, DE...).
2. Dashboard par country select karein > **Connect** > Android ka VPN permission dialog Allow karein.
3. "✔ Verified" sirf tab dikhta hai jab independent IP lookup (ipwho.is) selected country confirm kare.

## WireGuard config ka format
```
[Interface]
PrivateKey = <YOUR_PRIVATE_KEY>
Address = 10.0.0.2/32
DNS = 1.1.1.1

[Peer]
PublicKey = <SERVER_PUBLIC_KEY>
Endpoint = <SERVER_IP_OR_HOST>:51820
AllowedIPs = 0.0.0.0/0, ::/0
```
Config aap ka apna WireGuard server ya aisa VPN provider deta hai jo WireGuard files support karta ho. App koi server address khud nahi banati. Ek country ke 2+ servers add karein to rotation un ke beech chalti hai.

## Modes
- **Full-device**: sab apps tunnel se.
- **Workspace-only**: sirf is app ka browser.
- **Per-app**: aap ke diye hue package names (comma separated).

## Kill switch
- App ke andar: **Lockdown** browser ko block kar deta hai jab VPN protect na kar raha ho.
- Poore phone ke liye: Network Control > "Open Android VPN settings" > is app ke gear icon par **Always-on VPN** aur **Block connections without VPN** on karein.

## Troubleshooting
- *Connect fail*: config check karein (Endpoint, keys). Diagnostics chalayein.
- *IP unchanged / NOT verified*: mode per-app hai aur app list mein nahi, ya server ne traffic forward nahi kiya.
- *Google login refuse*: Google embedded browsers par sign-in rok sakta hai. Browser menu > "Open in external browser".
- *Rotation nahi ho rahi*: us country mein 2+ servers hone chahiye.
- *Build fail*: Actions log ka aakhri error dekhein.

## Limits (honest)
- Is code ko maine compile ya device par test nahi kiya (mere environment mein Android SDK aur internet nahi). Pehla build chalane par agar error aaye to Actions log bhej dein.
- Geo-IP databases galat ho sakte hain.
- Private tabs history/cache save nahi karte, lekin Android WebView cookies tabs ke beech share karta hai.
- Rotation app process ke zinda rehne par chalti hai; Android battery optimisation process rok de to rotation ruk sakti hai.

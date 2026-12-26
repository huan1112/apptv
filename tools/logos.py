#!/usr/bin/env python3
"""Rebuild app/src/main/assets/logos.txt from the public iptv-org lists. Needs only the standard library."""
import csv,io,re,urllib.request,pathlib
RAW="https://raw.githubusercontent.com/iptv-org/"
get=lambda p:urllib.request.urlopen(RAW+p,timeout=60).read().decode()
want=set()
for c in "vn us uk fr jp kr cn sg au de qa tr th tw".split():
    want|={m.split("@")[0] for m in re.findall(r'tvg-id="([^"]+)"',get(f"iptv/master/streams/{c}.m3u"))}
best={}
for r in csv.DictReader(io.StringIO(get("database/master/data/logos.csv"))):
    if (r["channel"] not in want and not r["channel"].endswith(".vn")) or r["feed"] or r["in_use"]!="TRUE" or r["format"] not in("PNG","JPEG","WebP") or not r["url"].startswith("https://") or "\t" in r["url"]: continue
    host=r["url"].split("/")[2]
    # Stable hosts first, then the size closest to what a card needs.
    rank=(0 if host=="upload.wikimedia.org" else 1 if host=="i.imgur.com" else 2,abs(int(float(r["width"] or 0))-400))
    if r["channel"] not in best or rank<best[r["channel"]][0]: best[r["channel"]]=(rank,r["url"])
out=pathlib.Path(__file__).parent.parent/"app/src/main/assets/logos.txt"
out.write_text("".join(f"{k}\t{v[1]}\n" for k,v in sorted(best.items())))
print(len(best),"logos",out.stat().st_size,"bytes")

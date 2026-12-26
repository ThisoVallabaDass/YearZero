import sys
from PIL import Image
o,n,w,h=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),int(sys.argv[4]); c=int(sys.argv[5]) if len(sys.argv)>5 else n
s=Image.new('RGB',(w*c,h*((n+c-1)//c)))
for i in range(n): s.paste(Image.open(f'out/{o}{i}.png').convert('RGB').resize((w,h)),(i%c*w,i//c*h))
s.save(f'out/{o}.png')

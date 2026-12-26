import json
L=json.load(open('light.json')); K=L['keys']
# hour: (discAz, discEl, sun x, sky colour/strength, ground colour/strength, lamp strength, glow, exposure)
R={0.0:(-7.5,3.8,1.5,('6F92E0',.80),('4A4468',.46),1.05,2.3,1.25),5.0:(-7.5,3,1.1,('8496D4',.62),('504C68',.46),.95,2.2,1.2),6.4:(8,3.2,1.2,('D8C0CC',1.25),('B08468',.85),.50,1.6,1.06),
 8.5:(30,28,1.35,('F2EADC',2.0),('E0B888',1.9),.16,1.2,1.0),12.0:(32,34,1.35,('F0ECE4',2.1),('E0B888',1.95),.12,1.0,1.0),16.2:(28,20,1.35,('F2E4D0',1.95),('E2B07C',1.85),.20,1.3,1.0),
 17.9:(8,3.0,1.35,('E0B4B0',1.25),('D08C5C',1.25),.55,1.8,1.04),18.8:(8,1.2,1.2,('B490C0',.82),('8E5A54',.8),.85,2.1,1.1),20.0:(-7.5,3.2,1.3,('7E8CD2',.62),('504A68',.48),1.05,2.3,1.2)}
for k in K:
    az,el,s,sky,gr,lamp,glow,ex=R[k['h']]; k['discAz']=az; k['discEl']=el; k['sun'][1]=round(k['sun'][1]*s,2); k['sky']=list(sky); k['ground']=list(gr); k['lamp'][1]=lamp; k['glow']=glow; k['exposure']=ex
for k in K:
    if k['h'] in (0.0,20.0): k['zenith'],k['mid'],k['haze']=(('050A22','0C2450','1E427A') if k['h']==0 else ('0A1234','1C2E66','3C5490')); k['shallow']='17567E'; k['crest']='3FA0B8'; k['disc'][1]=1.15; k['stars']=1.0
L['note']="Light in the captain's cabin through the day. Outside colours follow the deck's; sky, ground and lamp are what reaches the room. disc: degrees from the middle window."
json.dump(L,open('light_cabin.json','w')); print('ok')

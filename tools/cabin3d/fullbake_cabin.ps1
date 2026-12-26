param($q)
$d=Split-Path $MyInvocation.MyCommand.Path; $b='C:\Program Files\Blender Foundation\Blender 5.2\blender.exe'; $env:PYTHONDONTWRITEBYTECODE='1'; Set-Location $d
$sw=[Diagnostics.Stopwatch]::StartNew()
$run={ param($n,$list) Start-Process $b -ArgumentList (@('--background','--factory-startup','--python')+$list) -RedirectStandardOutput "$d\out\$n.txt" -RedirectStandardError "$d\out\$n.err.txt" -PassThru -WindowStyle Hidden }
$p=@((& $run 'b1' @("$d\bake_cabin.py",'--','images',$q)),(& $run 'b2' @("$d\bake_cabin.py",'--','vertices',$q)),(& $run 'b3' @("$d\dump_cabin.py")))
$p | Wait-Process -Timeout 560
Get-Content "$d\out\b1.txt","$d\out\b1.err.txt","$d\out\b2.txt","$d\out\b2.err.txt","$d\out\b3.txt","$d\out\b3.err.txt" | Select-String -Pattern 'BAKED|Traceback|Error:|PROXY|DUMP|line \d+' | Select-Object -First 40
python package_cabin.py tex; "all took $([int]$sw.Elapsed.TotalSeconds)s"

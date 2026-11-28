"""Run the retained geometry and combat timing fixtures against an existing Loom build.

Requires Java 21, compiled main and client classes, processed resources and
the Loom runServer classpath. Runs fixtures without starting Minecraft.
"""
import argparse
import json
import os
import re
from pathlib import Path
import shutil
import subprocess

MOD = Path(__file__).resolve().parents[1]
OUT = MOD.parent / 'target/v9-geometry'
OUT.mkdir(parents=True, exist_ok=True)
java_home = os.environ.get('JAVA_HOME')
if not java_home and os.environ.get('APPDATA'):
    candidate = Path(os.environ['APPDATA']) / '.minecraft/runtime/java-runtime-delta'
    if candidate.is_dir(): java_home = str(candidate)
suffix = '.exe' if os.name == 'nt' else ''
java = str(Path(java_home)/('bin/java'+suffix)) if java_home else shutil.which('java')
javac = str(Path(java_home)/('bin/javac'+suffix)) if java_home else shutil.which('javac')
if not java or not javac: raise RuntimeError('Configure a Java 21 JDK in JAVA_HOME')
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--classpath-file', type=Path, default=MOD/'build/loom-cache/argFiles/runServer',
                    help='Two-line Java classpath argfile for this compiled checkout')
argfile = parser.parse_args().classpath_file
lines = argfile.read_text(encoding='utf-8-sig').splitlines()
if len(lines) != 2 or lines[0].strip() not in {'-classpath','-cp','--class-path'}:
    raise ValueError('Expected the generated two-line Loom runServer classpath')
classpath = lines[1].strip().strip('"')
if str(MOD/'build/classes/java/main') not in classpath:
    raise ValueError('Build the current fullmod main classes first')
fixtures = sorted((MOD/'tools/fixtures/v9').glob('*.java')) + sorted((MOD/'tools/fixtures/page_frames').glob('*.java'))
classes = OUT/'classes'
classes.mkdir(exist_ok=True)

def invoke(executable, name, arguments):
    file = OUT/(name+'.args')
    file.write_text('\n'.join(json.dumps(str(value),ensure_ascii=False) for value in arguments)+'\n',encoding='utf-8')
    result = subprocess.run([executable,'@'+str(file)],capture_output=True,text=True,encoding='utf-8',errors='replace')
    output = result.stdout+result.stderr
    (OUT/(name+'.log')).write_text(output,encoding='utf-8')
    print(output,end='')
    result.check_returncode()

invoke(javac,'compile',['-proc:none','--release','21','-encoding','UTF-8','-cp',classpath,'-d',classes,*fixtures])
for fixture in fixtures:
    package = re.search(r'^package\s+([\w.]+);', fixture.read_text(encoding='utf-8'), re.MULTILINE)
    main_class = f'{package[1]}.{fixture.stem}' if package else fixture.stem
    invoke(java,fixture.stem,['-cp',str(classes)+os.pathsep+classpath,main_class])

client_fixture = MOD/'tools/fixtures/page_frames/client/CastFrameCurveFixture.java'
client_classpath = str(MOD/'build/classes/java/client') + os.pathsep + classpath
invoke(javac, 'client-curve-compile', ['-proc:none', '--release', '21', '-encoding', 'UTF-8',
                                      '-cp', client_classpath, '-d', classes, client_fixture])
invoke(java, client_fixture.stem, ['-cp', str(classes) + os.pathsep + client_classpath,
                                   'dev.mobarena.fullmod.client.CastFrameCurveFixture'])

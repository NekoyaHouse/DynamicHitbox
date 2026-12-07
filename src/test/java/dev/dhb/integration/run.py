"""Run isolated Forge GameTests using the JDK and Gradle cache from build.ps1."""
import argparse
import gzip
import json
import os
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile


def empty_structure():
    """Encode a Minecraft 1.20.1 structure containing only air."""
    def text(value):
        return struct.pack('>H', len(value)) + value.encode('ascii')

    def tag(kind, name, payload):
        return bytes([kind]) + text(name) + payload

    def seq(name, kind, count, payload=b''):
        return tag(9, name, struct.pack('>Bi', kind, count) + payload)

    fields = (tag(3, 'DataVersion', struct.pack('>i', 3465))
              + seq('size', 3, 3, struct.pack('>iii', 6, 4, 7))
              + seq('palette', 10, 1, tag(8, 'Name', text('minecraft:air')) + b'\0')
              + seq('blocks', 10, 0) + seq('entities', 10, 0))
    return gzip.compress(tag(10, '', fields + b'\0'), mtime=0)


def main():
    tools = Path.home() / 'Desktop/MineCarftBuild/Tools'
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--tacz', action='store_true', help='Test default TaCZ compensation with TaCZ Tweaks')
    mode.add_argument('--native', action='store_true', help='Test native compensation with TaCZ and TaCZ Tweaks')
    parser.add_argument('--fixture-mods', type=Path, default=tools / 'dhb-fixture-mods',
                        help='Isolated fixture jars (default: %(default)s)')
    options = parser.parse_args()
    mods = options.fixture_mods.resolve()
    tacz = ('tacz-1.20.1', '1.1.8-hotfix2')
    kff_jar = mods / 'kotlinforforge-4.12.0-all.jar'
    tacz_jar = mods / ('%s-%s.jar' % tacz)
    runtime_mods = [tacz, ('tacz-tweaks', '2.14.2-all'), ('yet_another_config_lib_v3', '3.6.6+1.20.1-forge')]
    required = [kff_jar, tacz_jar]
    if options.tacz or options.native:
        required.extend(mods / f'{name}-{version}.jar' for name, version in runtime_mods[1:])
    for jar in required:
        if not jar.is_file():
            parser.error(f'Missing fixture: {jar}. Set --fixture-mods to an isolated jar directory.')
    here = Path(__file__).resolve().parent
    root = here.parents[5]
    temp = Path(os.getenv('LOCALAPPDATA', tempfile.gettempdir())) / 'Temp/opencode'
    temp.mkdir(parents=True, exist_ok=True)
    scratch = Path(tempfile.mkdtemp(prefix='dhb-player-rays-', dir=temp))
    print('GameTest scratch:', scratch, flush=True)
    for name in ['build.gradle', 'gradlew.bat', 'settings.gradle', 'gradle.properties']:
        shutil.copy2(root / name, scratch / name)
    shutil.copytree(root / 'gradle', scratch / 'gradle')
    main_src = scratch / 'src/main'
    shutil.copytree(root / 'src/main', main_src)
    tests = main_src / 'java/dev/dhb/integration'
    tests.mkdir(parents=True)
    shutil.copy2(here / 'PlayerRayGameTest.java', tests)
    structures = main_src / 'resources/data/dhb/structures'
    structures.mkdir(parents=True, exist_ok=True)
    (structures / 'empty.nbt').write_bytes(empty_structure())
    with (scratch / 'build.gradle').open('a') as build:
        build.write("\nminecraft.runs.create('gameTestServer') { property 'forge.enabledGameTestNamespaces', 'dhb' }\n")
        if options.tacz or options.native:
            fixture = 'NativeRayGameTest' if options.native else 'TaczRayGameTest'
            shutil.copy2(here / f'{fixture}.java.fixture', tests / f'{fixture}.java')
            local = scratch / 'fixture-mods'
            local.mkdir()
            build.write("repositories { flatDir { dirs 'fixture-mods' } }\n")
            for artifact, version in runtime_mods:
                shutil.copy2(mods / f'{artifact}-{version}.jar', local)
                build.write(f"dependencies {{ runtimeOnly fg.deobf('fixture:{artifact}:{version}') }}\n")
            build.write("minecraft.runs.gameTestServer.property 'mixin.env.remapRefMap', 'true'\n"
                        "minecraft.runs.gameTestServer.property 'mixin.env.refMapRemappingFile', "
                        "file('build/createSrgToMcp/output.srg').absolutePath\n"
                        "tasks.matching { it.name == 'runGameTestServer' }.configureEach { dependsOn 'createSrgToMcp' }\n")
    if options.native:
        config = scratch / 'run/gameTestServer/config/dhb-lag-compensation.json'
        config.parent.mkdir(parents=True, exist_ok=True)
        config.write_text(json.dumps(dict(mode='native', maxHistoryTicks=6, fullCompensationPingMs=300,
                                          predictOneTick=True)), encoding='utf-8')
    env = os.environ.copy()
    env.setdefault('GRADLE_USER_HOME', str(tools / 'gradle-home'))
    if (tools / 'truststore.p12').is_file():
        env['JAVA_TOOL_OPTIONS'] = (env.get('JAVA_TOOL_OPTIONS', '') + f' "-Djavax.net.ssl.trustStore={tools / "truststore.p12"}"'
                                   ' -Djavax.net.ssl.trustStorePassword=changeit -Djavax.net.ssl.trustStoreType=PKCS12')
    log = scratch / 'gametest.log'
    with log.open('wb') as out:
        result = subprocess.run([str(scratch / 'gradlew.bat'), '--offline', 'runGameTestServer',
                                 f'-PtaczJar={tacz_jar}', f'-PkffJar={kff_jar}'],
                                cwd=scratch, env=env, stdout=out, stderr=subprocess.STDOUT)
    output = log.read_text(encoding='utf-8', errors='replace')
    print('\n'.join(output.splitlines()[-25:]))
    expected = 3 if options.tacz or options.native else 2
    if result.returncode or f'All {expected} required tests passed' not in output:
        raise SystemExit(f'GameTest did not pass. See {log}')


if __name__ == '__main__':
    main()

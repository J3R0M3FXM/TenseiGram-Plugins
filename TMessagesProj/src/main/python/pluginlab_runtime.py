"""Independent host adapter for the vendored exteraGram SDK.

No plugin code executes while inspecting/installing files. Only enable() imports it.
"""
import ast
import importlib.util
import json
from pathlib import Path
import re
import sys

# Avoid accumulating compiled plugin copies in user storage.
sys.dont_write_bytecode = True

MAX_PLUGIN_BYTES = 2 * 1024 * 1024
MAX_SOURCE_BYTES = 32 * 1024 * 1024
SDK_VERSION = '1.4.6.5'
APP_VERSION = '13.2.1'
_instances = {}
_settings = {}
_plugins_dir = None


def inspect_source(source):
    if len(source.encode('utf-8')) > MAX_PLUGIN_BYTES:
        raise ValueError('Plugin source exceeds 2 MiB')
    tree = ast.parse(source)
    metadata = {}
    fields = {'__id__', '__name__', '__description__', '__author__', '__version__',
              '__icon__', '__app_version__', '__sdk_version__', '__requirements__'}
    for node in tree.body:
        if isinstance(node, (ast.Assign, ast.AnnAssign)):
            targets = node.targets if isinstance(node, ast.Assign) else [node.target]
            for target in targets:
                if isinstance(target, ast.Name) and target.id in fields:
                    try:
                        metadata[target.id.strip('_')] = ast.literal_eval(node.value)
                    except (ValueError, TypeError):
                        raise ValueError(f'{target.id} must be literal metadata') from None
    plugin_id = metadata.get('id', '')
    reserved = set(sys.stdlib_module_names) | set(sys.builtin_module_names)
    reserved |= {file.stem for file in Path(__file__).parent.glob('*.py')}
    if (not isinstance(plugin_id, str) or
            not re.fullmatch(r'[A-Za-z][A-Za-z0-9_]{0,63}', plugin_id) or
            plugin_id in reserved or plugin_id in {'java', 'android', 'com', 'org', 'ui', 'extera_utils'}):
        raise ValueError('Plugin ID must be a non-reserved identifier of up to 64 characters')
    for key in ('name', 'description', 'author', 'version', 'icon', 'app_version', 'sdk_version'):
        if key in metadata and not isinstance(metadata[key], str):
            raise ValueError(f'{key} must be text')
    requirements = metadata.get('requirements', [])
    if not isinstance(requirements, list) or not all(isinstance(x, str) for x in requirements):
        raise ValueError('Plugin requirements must be a list of strings')
    return metadata


def inspect_file(path):
    file = Path(path)
    if file.stat().st_size > MAX_PLUGIN_BYTES:
        raise ValueError('Plugin source exceeds 2 MiB')
    return json.dumps(inspect_source(file.read_text(encoding='utf-8')))


def start(directory):
    global _plugins_dir
    _plugins_dir = Path(directory)
    _plugins_dir.mkdir(parents=True, exist_ok=True)
    import _sdk_version
    _sdk_version.__start__()
    import plugin_settings
    from java.util import HashMap
    plugin_settings.init(str(_plugins_dir), HashMap())
    # Fail immediately if the SDK/Java bridge cannot initialize, before enabling plugins.
    import base_plugin
    return SDK_VERSION


def _check_versions(metadata):
    from packaging.specifiers import SpecifierSet
    for key, version in [('app_version', APP_VERSION), ('sdk_version', SDK_VERSION)]:
        constraint = metadata.get(key, '')
        if constraint:
            if constraint[0].isdigit():
                constraint = '>=' + constraint
            if version not in SpecifierSet(constraint):
                raise ValueError(f'Plugin requires {key} {constraint}; host provides {version}')
    # No dynamic pip installs: dependencies must be shipped and reviewed with the host.
    from importlib.metadata import version as installed_version, PackageNotFoundError
    from packaging.requirements import Requirement
    for text in metadata.get('requirements', []):
        requirement = Requirement(text)
        if requirement.url:
            raise ValueError('URL requirements are not supported')
        try:
            version = installed_version(requirement.name)
        except PackageNotFoundError:
            raise ValueError(f'Dependency not bundled: {requirement.name}') from None
        if requirement.specifier and version not in requirement.specifier:
            raise ValueError(f'Bundled dependency does not satisfy: {text}')


def enable(plugin_id):
    if plugin_id in _instances:
        return
    path = _plugins_dir / (plugin_id + '.py')
    metadata = inspect_source(path.read_text(encoding='utf-8'))
    if metadata['id'] != plugin_id:
        raise ValueError('Installed file ID mismatch')
    _check_versions(metadata)
    from base_plugin import BasePlugin
    from extera_utils import lifecycle
    lifecycle.begin(plugin_id)
    try:
        with lifecycle.plugin_context(plugin_id):
            spec = importlib.util.spec_from_file_location(plugin_id, path)
            module = importlib.util.module_from_spec(spec)
            sys.modules[plugin_id] = module
            spec.loader.exec_module(module)
            cls = BasePlugin._findPluginClass(module)
            if cls is None:
                raise ValueError('Plugin must provide a BasePlugin subclass')
            instance = cls()
            for key in ('id', 'name', 'description', 'author', 'version', 'icon', 'requirements'):
                setattr(instance, key, metadata.get(key, [] if key == 'requirements' else ''))
            instance.enabled = instance.initialized = True
            _instances[plugin_id] = instance
            instance.on_plugin_load()
    except BaseException:
        disable(plugin_id)
        raise


def disable(plugin_id):
    from base_plugin import BasePlugin
    from extera_utils import lifecycle
    instance = _instances.pop(plugin_id, None)
    lifecycle.stop(plugin_id)
    try:
        if instance:
            instance.enabled = False
            instance._invoke_plugin_unload()
    finally:
        BasePlugin._cleanup(plugin_id)
        _settings.pop(plugin_id, None)
        sys.modules.pop(plugin_id, None)


def stop():
    for plugin_id in tuple(_instances):
        try:
            disable(plugin_id)
        except BaseException:
            pass
    import _sdk_version
    _sdk_version.__stop__()


def invoke(plugin_id, method, *args):
    instance = _instances.get(plugin_id)
    if instance:
        from extera_utils.lifecycle import plugin_context
        with plugin_context(plugin_id):
            return getattr(instance, method)(*args)


def app_event(event):
    from base_plugin import AppEvent
    value = AppEvent(event)
    for plugin_id in tuple(_instances):
        try:
            invoke(plugin_id, 'on_app_event', value)
        except BaseException:
            # A plugin's event callback must not prevent other plugins from
            # receiving the event or prevent the host from stopping the engine.
            import traceback
            sys.stderr.write(traceback.format_exc())


def settings_json(plugin_id):
    from plugin_settings import get_setting
    definitions = invoke(plugin_id, 'create_settings') or []
    _settings[plugin_id] = definitions
    output = []
    for index, row in enumerate(definitions):
        data = {'index': index, 'type': getattr(row, 'type', 'unsupported'),
                'text': getattr(row, 'text', getattr(row, 'hint', '')), 'subtext': getattr(row, 'subtext', '') or ''}
        if hasattr(row, 'key'):
            data['key'] = row.key
            data['value'] = get_setting(plugin_id, row.key, getattr(row, 'default', ''))
        if hasattr(row, 'items'):
            data['items'] = list(row.items)
        output.append(data)
    return json.dumps(output)


def change_setting(plugin_id, index, value_json):
    from plugin_settings import set_setting
    row = _settings[plugin_id][index]
    value = json.loads(value_json)
    set_setting(plugin_id, row.key, value)
    callback = getattr(row, 'on_change', None)
    if callback:
        callback(value)


def click_setting(plugin_id, index, view):
    row = _settings[plugin_id][index]
    callback = getattr(row, 'on_click', None)
    if callback:
        callback(view)


def menu_callback(plugin_id, callback, java_context):
    from extera_utils.lifecycle import plugin_context
    # Chaquopy's Java Set proxy need not implement Python's iteration protocol.
    # Use java.util.Iterator explicitly and preserve Java values for SDK callbacks.
    context = {}
    entries = java_context.entrySet().iterator()
    while entries.hasNext():
        entry = entries.next()
        context[str(entry.getKey())] = entry.getValue()
    with plugin_context(plugin_id):
        return callback(context)

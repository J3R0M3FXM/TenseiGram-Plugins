"""Host loader rollback tests; Android SDK behavior still needs device acceptance."""
import importlib.util
import enum
import io
from pathlib import Path
import sys
import tempfile
import types
import unittest
from unittest.mock import patch

SDK = Path(__file__).resolve().parents[1] / 'TMessagesProj/src/main/python'
sys.path.insert(0, str(SDK))
import _sdk_version
from extera_utils import lifecycle
import pluginlab_runtime as runtime


class HostPlugin:
    cleaned = []

    @staticmethod
    def _findPluginClass(module):
        return module.Entry

    @staticmethod
    def _cleanup(plugin_id):
        HostPlugin.cleaned.append(plugin_id)

    def _invoke_plugin_unload(self):
        self.on_plugin_unload()

    def on_plugin_unload(self):
        pass


class LifecycleTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        runtime._plugins_dir = Path(self.directory.name)
        runtime._instances.clear()
        HostPlugin.cleaned.clear()
        self.patch = patch.dict(sys.modules, {'base_plugin': types.SimpleNamespace(BasePlugin=HostPlugin, AppEvent=enum.Enum('AppEvent', {'STOP': 'app_stop'}))})
        self.patch.start()
        # Version/dependency checks use the Android-bundled packaging distribution;
        # these tests isolate rollback without installing packages on the phone.
        self.version_patch = patch.object(runtime, '_check_versions')
        self.version_patch.start()
        _sdk_version.__start__()

    def tearDown(self):
        for plugin_id in list(runtime._instances):
            runtime.disable(plugin_id)
        self.version_patch.stop()
        self.patch.stop()
        self.directory.cleanup()

    def plugin(self, plugin_id, body):
        source = f"__id__ = {plugin_id!r}\nfrom base_plugin import BasePlugin\nclass Entry(BasePlugin):\n{body}\n"
        (runtime._plugins_dir / (plugin_id + '.py')).write_text(source)

    def test_menu_context_accepts_non_iterable_java_entry_set(self):
        message = object()
        fragment = object()
        values = [("message", message), ("fragment", fragment), ("account", 0), ("user", None)]

        class Entry:
            def __init__(self, pair):
                self.pair = pair
            def getKey(self):
                return self.pair[0]
            def getValue(self):
                return self.pair[1]

        class Iterator:
            index = 0
            def hasNext(self):
                return self.index < len(values)
            def next(self):
                entry = Entry(values[self.index])
                self.index += 1
                return entry

        class EntrySet:
            def iterator(self):
                return Iterator()

        class JavaMap:
            def entrySet(self):
                return EntrySet()

        received = []
        runtime.menu_callback('host_menu_context', received.append, JavaMap())
        self.assertEqual(len(received), 1)
        self.assertIs(received[0]['message'], message)
        self.assertIs(received[0]['fragment'], fragment)
        self.assertEqual(received[0]['account'], 0)
        self.assertIsNone(received[0]['user'])

    def test_failed_load_rolls_back_module_and_lifecycle(self):
        self.plugin('host_load_failure', '    def on_plugin_load(self):\n        raise RuntimeError("intentional load failure")')
        with self.assertRaisesRegex(RuntimeError, 'intentional load failure'):
            runtime.enable('host_load_failure')
        self.assertNotIn('host_load_failure', runtime._instances)
        self.assertNotIn('host_load_failure', sys.modules)
        self.assertIn('host_load_failure', HostPlugin.cleaned)
        self.assertTrue(lifecycle._scopes['host_load_failure'].stop_event.is_set())

    def test_event_failure_does_not_skip_other_plugins(self):
        self.plugin('host_event_failure', '    def on_plugin_load(self):\n        pass\n    def on_app_event(self, event):\n        raise RuntimeError("intentional event failure")')
        self.plugin('host_event_success', '    received = False\n    def on_plugin_load(self):\n        pass\n    def on_app_event(self, event):\n        self.received = True')
        runtime.enable('host_event_failure')
        runtime.enable('host_event_success')
        with patch('sys.stderr', io.StringIO()):
            runtime.app_event('app_stop')
        self.assertTrue(runtime._instances['host_event_success'].received)

    def test_disable_cleans_even_when_unload_raises(self):
        self.plugin('host_unload_failure', '    def on_plugin_load(self):\n        pass\n    def on_plugin_unload(self):\n        raise RuntimeError("intentional unload failure")')
        runtime.enable('host_unload_failure')
        self.assertIn('host_unload_failure', runtime._instances)
        with self.assertRaisesRegex(RuntimeError, 'intentional unload failure'):
            runtime.disable('host_unload_failure')
        self.assertNotIn('host_unload_failure', runtime._instances)
        self.assertNotIn('host_unload_failure', sys.modules)
        self.assertIn('host_unload_failure', HostPlugin.cleaned)


if __name__ == '__main__':
    unittest.main()

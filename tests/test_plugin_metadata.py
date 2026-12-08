import importlib.util
from pathlib import Path
import tempfile
import unittest

SOURCE = Path(__file__).resolve().parents[1] / 'TMessagesProj/src/main/python/pluginlab_runtime.py'
spec = importlib.util.spec_from_file_location('pluginlab_runtime', SOURCE)
runtime = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runtime)


class MetadataTests(unittest.TestCase):
    def test_inspection_does_not_execute_source(self):
        with tempfile.TemporaryDirectory() as directory:
            marker = Path(directory) / 'executed'
            source = f"__id__ = 'metadata_test'\nopen({str(marker)!r}, 'w').write('executed')"
            self.assertEqual(runtime.inspect_source(source)['id'], 'metadata_test')
            self.assertFalse(marker.exists())

    def test_path_traversal_and_module_shadowing_rejected(self):
        for value in ['../escape', '/absolute', 'os', 'json', 'base_plugin', 'pluginlab_runtime', 'java', 'ui']:
            with self.subTest(value=value), self.assertRaises(ValueError):
                runtime.inspect_source('__id__ = ' + repr(value))

    def test_metadata_expressions_are_not_executed(self):
        with self.assertRaises(ValueError):
            runtime.inspect_source("__id__ = str('computed')")

    def test_size_limit_before_parse(self):
        with self.assertRaisesRegex(ValueError, '2 MiB'):
            runtime.inspect_source(' ' * (runtime.MAX_PLUGIN_BYTES + 1))

    def test_smoke_plugin_is_valid(self):
        # Resolve from repository root independently of the SDK source layout.
        example = Path(__file__).resolve().parents[1] / 'examples/pluginlab_hello.plugin'
        self.assertEqual(runtime.inspect_source(example.read_text())['id'], 'pluginlab_hello')


if __name__ == '__main__':
    unittest.main()

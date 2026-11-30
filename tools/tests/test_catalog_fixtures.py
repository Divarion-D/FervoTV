import gzip
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location('catalog', Path(__file__).resolve().parents[1] / 'catalog-fixtures.py')
catalog = importlib.util.module_from_spec(spec)
spec.loader.exec_module(catalog)


class CatalogFixturesTest(unittest.TestCase):
    def test_small_counts_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'input'
            result = catalog.generate('small', path, max_bytes=100000)
            data = path.read_bytes()
            self.assertEqual(100, data.count(b'type="live"'))
            self.assertEqual(150, data.count(b'type="movie"'))
            self.assertEqual(len(data), result['unpacked_bytes'])
            self.assertEqual(len(data), result['stored_bytes'])
            with self.assertRaises(FileExistsError):
                catalog.generate('small', path, max_bytes=100000)
            self.assertEqual(data, path.read_bytes())

    def test_small_xml_sizes_and_parse(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'input'
            result = catalog.generate('epg', path, max_bytes=100000, xml_bytes=50000)
            xml = gzip.decompress(path.read_bytes())
            root = ET.fromstring(xml)
            self.assertEqual(400, len(root.findall('channel')))
            self.assertTrue(root.findall('programme'))
            self.assertGreaterEqual(len(xml), 50000)
            self.assertLess(len(xml), 58192)
            self.assertEqual(len(xml), result['unpacked_bytes'])
            self.assertEqual(path.stat().st_size, result['stored_bytes'])

    def test_byte_time_storage_budgets_clean_partial_file(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / 'input'
            with self.assertRaisesRegex(RuntimeError, 'budget'):
                catalog.generate('small', path, max_bytes=100)
            self.assertFalse(path.exists())
            with patch.object(catalog.time, 'monotonic', side_effect=[0, 2]):
                with self.assertRaisesRegex(RuntimeError, 'budget'):
                    catalog.generate('small', path, max_bytes=100000, seconds=1)
            self.assertFalse(path.exists())
            with patch.object(catalog.shutil, 'disk_usage', return_value=catalog.shutil._ntuple_diskusage(10, 9, 1)):
                with self.assertRaisesRegex(RuntimeError, 'storage'):
                    catalog.generate('small', path)
            self.assertFalse(path.exists())


if __name__ == '__main__':
    unittest.main()

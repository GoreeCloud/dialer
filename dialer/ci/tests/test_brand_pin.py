"""Offline source-integrity regression for the approved launcher and license."""
import hashlib
import json
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]

class BrandPinTest(unittest.TestCase):
    def test_approved_resources_and_license_match_pins(self):
        pin = json.loads((ROOT / "brand-pin.json").read_text())
        self.assertEqual(pin["revision"], "b7ed193f1d364786d63e4f8232bced7aa109b67b")
        expected = {
            "app/src/main/res/drawable/dialer_launcher_foreground.xml",
            "app/src/main/res/drawable/dialer_launcher_monochrome.xml",
            "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
            "app/src/main/res/values/launcher_colors.xml",
            "app/src/main/assets/licenses/MATERIAL-ICONS-LICENSE.txt",
        }
        self.assertEqual(set(pin["sha256"]), expected)
        for path, digest in pin["sha256"].items():
            self.assertEqual(hashlib.sha256((ROOT / path).read_bytes()).hexdigest(), digest, path)
        self.assertIn("Apache License", (ROOT / "app/src/main/assets/licenses/MATERIAL-ICONS-LICENSE.txt").read_text())
        self.assertIn("Google Material Icons", (ROOT / "app/src/main/assets/licenses/MATERIAL-ICONS-NOTICE.txt").read_text())

    def test_manifest_uses_approved_launcher(self):
        ns = "{http://schemas.android.com/apk/res/android}"
        app = ET.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot().find("application")
        self.assertEqual(app.attrib[ns + "icon"], "@mipmap/ic_launcher")

    def test_themed_icon_uses_the_approved_one_color_layer(self):
        ns = "{http://schemas.android.com/apk/res/android}"
        icon = ET.parse(ROOT / "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml").getroot()
        self.assertEqual(icon.find("monochrome").attrib[ns + "drawable"], "@drawable/dialer_launcher_monochrome")

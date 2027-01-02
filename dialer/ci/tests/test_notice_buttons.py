import importlib.util
import pathlib
import unittest

path = pathlib.Path(__file__).parents[1] / "notice-buttons.py"
spec = importlib.util.spec_from_file_location("buttons", path)
buttons = importlib.util.module_from_spec(spec)
spec.loader.exec_module(buttons)


class NoticeButtons(unittest.TestCase):
    """A drawn notification, 1080 wide: three pills of 250 by 116 with 16 between them."""

    def picture(self, pills=3):
        def pixel(x, y):
            for index in range(3 - pills, 3):
                left = 200 + index * 266
                if left <= x < left + 250 and 600 <= y < 716:
                    return buttons.RED if index == 2 else (90, 70, 72)
            return (59, 40, 41)
        return pixel

    def test_mute_stands_two_pills_before_end(self):
        x, y, wide, high = buttons.find(1080, 2400, self.picture())
        self.assertEqual((wide, high), (250, 116))
        self.assertAlmostEqual(x, 325, delta=4)
        self.assertAlmostEqual(y, 658, delta=2)

    def test_without_end_there_is_nothing_to_press(self):
        with self.assertRaises(SystemExit):
            buttons.find(1080, 2400, lambda x, y: (59, 40, 41))


if __name__ == "__main__":
    unittest.main()

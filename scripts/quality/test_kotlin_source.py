"""Self-test for the Kotlin helpers: python3 -m unittest discover scripts/quality"""

import unittest

from kotlin_source import functions, mask

SAMPLE = '''package x

/* a { nested /* comment } */ still } */
@Composable
fun Card(label: String = "}{", onClick: () -> Unit) {
    val s = "price: ${if (true) { "a}" } else "b"}"
    val c = '}'
    val raw = """
        { not code
    """
    Text("$label // not a comment {")
}

private fun helper(): Int = 1

fun plain(): String {
    return "x"
}
'''


class KotlinSourceTest(unittest.TestCase):
    def test_mask_keeps_line_count(self):
        self.assertEqual(SAMPLE.count("\n"), mask(SAMPLE).count("\n"))

    def test_braces_in_strings_and_comments_are_ignored(self):
        fns = {f.name: f for f in functions(SAMPLE)}
        self.assertEqual({"Card", "plain"}, set(fns))
        self.assertTrue(fns["Card"].composable)
        self.assertEqual(8, fns["Card"].lines)
        self.assertFalse(fns["plain"].composable)
        self.assertEqual(3, fns["plain"].lines)


if __name__ == "__main__":
    unittest.main()

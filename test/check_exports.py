"""Check emulator exports after following the two-page test in README.md."""
from pathlib import Path
from PIL import Image
import fitz

folder = Path('build/exports')
pdf = fitz.open(folder/'sample.pdf')
assert len(pdf) == 2
for i, extension in enumerate(('jpg', 'png')):
    page = pdf[i]
    assert abs(page.rect.width - 595) < 2 and abs(page.rect.height - 842) < 2
    pix = page.get_pixmap(matrix=fitz.Matrix(3, 3))
    preview = Image.frombytes('RGB', (pix.width, pix.height), pix.samples)
    with Image.open(folder/f'sample-{i+1:03}.{extension}') as img:
        assert img.format == ('JPEG' if i == 0 else 'PNG')
        assert img.width > 1700 and img.height > 2450
        def bounds(image):
            gray = image.convert('L').point(lambda p: 255 if p < 160 else 0)
            return gray.getbbox()
        a, b = bounds(preview), bounds(img)
        assert a and b and max(abs(x-y) for x,y in zip(a,b)) < 6, (a,b)
        print(i+1, img.format, img.size, page.rect, a, b)


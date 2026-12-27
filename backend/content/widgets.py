from django import forms
from django.contrib.admin.widgets import AdminFileWidget
from django.utils.html import format_html

from content.images import file_url, process_image


class PhotoWidget(AdminFileWidget):
    """The admin's file input, with the current photo above it."""

    def render(self, name, value, attrs=None, renderer=None):
        file_input = super().render(name, value, attrs, renderer)
        if not self.is_initial(value):
            return file_input
        return format_html(
            '<div><a href="{0}" target="_blank"><img src="{0}" alt="" '
            'style="display:block;max-height:120px;margin-bottom:8px"></a>{1}</div>',
            file_url(value),
            file_input,
        )


class PhotoField(forms.ImageField):
    """An upload that is checked, resized and converted before it is stored."""

    widget = PhotoWidget

    def to_python(self, data):
        return None if data in self.empty_values else process_image(data)

"""OpenGL без сторонних библиотек: контекст WGL через ctypes, кадр вне экрана, шейдеры.

Только Windows: невидимое окно даёт контекст драйвера видеокарты (нужен OpenGL 3.3+),
рисуем в свой кадровый буфер (FBO) и читаем пиксели обратно в numpy.

    with Context() as gl:
        target = Framebuffer(gl, 64, 64)
        program = Program(gl, VERTEX, FRAGMENT)
        ...
        pixels = target.read()      # (64, 64, 4) uint8, первая строка — верх кадра
"""
import ctypes
import sys
from ctypes import wintypes

import numpy as np

if sys.platform != 'win32':
    raise ImportError('tools/gl.py работает только в Windows (контекст через WGL)')

GL_TRIANGLES = 0x0004
GL_UNSIGNED_BYTE = 0x1401
GL_FLOAT = 0x1406
GL_RGBA = 0x1908
GL_RGBA8 = 0x8058
GL_DEPTH_COMPONENT24 = 0x81A6
GL_DEPTH_TEST = 0x0B71
GL_LESS = 0x0201
GL_COLOR_BUFFER_BIT = 0x4000
GL_DEPTH_BUFFER_BIT = 0x0100
GL_VERSION = 0x1F02
GL_RENDERER = 0x1F01
GL_PACK_ALIGNMENT = 0x0D05
GL_UNPACK_ALIGNMENT = 0x0CF5
GL_TEXTURE_2D = 0x0DE1
GL_TEXTURE0 = 0x84C0
GL_TEXTURE_MIN_FILTER = 0x2801
GL_TEXTURE_MAG_FILTER = 0x2800
GL_TEXTURE_WRAP_S = 0x2802
GL_TEXTURE_WRAP_T = 0x2803
GL_NEAREST = 0x2600
GL_CLAMP_TO_EDGE = 0x812F
GL_FRAMEBUFFER = 0x8D40
GL_RENDERBUFFER = 0x8D41
GL_COLOR_ATTACHMENT0 = 0x8CE0
GL_DEPTH_ATTACHMENT = 0x8D00
GL_FRAMEBUFFER_COMPLETE = 0x8CD5
GL_ARRAY_BUFFER = 0x8892
GL_STATIC_DRAW = 0x88E4
GL_VERTEX_SHADER = 0x8B31
GL_FRAGMENT_SHADER = 0x8B30
GL_COMPILE_STATUS = 0x8B81
GL_LINK_STATUS = 0x8B82
GL_INFO_LOG_LENGTH = 0x8B84
GL_TRUE = 1
GL_FALSE = 0

MIN_VERSION = (3, 3)

_CS_OWNDC = 0x0020
_WS_POPUP = 0x80000000
_PFD_DOUBLEBUFFER = 0x00000001
_PFD_DRAW_TO_WINDOW = 0x00000004
_PFD_SUPPORT_OPENGL = 0x00000020
_PFD_TYPE_RGBA = 0
_PFD_MAIN_PLANE = 0
_ERROR_CLASS_ALREADY_EXISTS = 1410
_WINDOW_CLASS = 'BackpackArenaGL'

_GLenum = ctypes.c_uint
_GLuint = ctypes.c_uint
_GLint = ctypes.c_int
_GLsizei = ctypes.c_int
_GLfloat = ctypes.c_float
_GLboolean = ctypes.c_ubyte
_GLbitfield = ctypes.c_uint
_GLsizeiptr = ctypes.c_ssize_t
_P = ctypes.POINTER
_HGLRC = wintypes.HANDLE


class _PixelFormat(ctypes.Structure):
    _fields_ = [('nSize', wintypes.WORD), ('nVersion', wintypes.WORD), ('dwFlags', wintypes.DWORD),
                ('iPixelType', ctypes.c_ubyte), ('cColorBits', ctypes.c_ubyte),
                ('cRedBits', ctypes.c_ubyte), ('cRedShift', ctypes.c_ubyte),
                ('cGreenBits', ctypes.c_ubyte), ('cGreenShift', ctypes.c_ubyte),
                ('cBlueBits', ctypes.c_ubyte), ('cBlueShift', ctypes.c_ubyte),
                ('cAlphaBits', ctypes.c_ubyte), ('cAlphaShift', ctypes.c_ubyte),
                ('cAccumBits', ctypes.c_ubyte), ('cAccumRedBits', ctypes.c_ubyte),
                ('cAccumGreenBits', ctypes.c_ubyte), ('cAccumBlueBits', ctypes.c_ubyte),
                ('cAccumAlphaBits', ctypes.c_ubyte), ('cDepthBits', ctypes.c_ubyte),
                ('cStencilBits', ctypes.c_ubyte), ('cAuxBuffers', ctypes.c_ubyte),
                ('iLayerType', ctypes.c_ubyte), ('bReserved', ctypes.c_ubyte),
                ('dwLayerMask', wintypes.DWORD), ('dwVisibleMask', wintypes.DWORD),
                ('dwDamageMask', wintypes.DWORD)]


class _WindowClass(ctypes.Structure):
    _fields_ = [('style', wintypes.UINT), ('lpfnWndProc', ctypes.c_void_p), ('cbClsExtra', ctypes.c_int),
                ('cbWndExtra', ctypes.c_int), ('hInstance', wintypes.HINSTANCE), ('hIcon', wintypes.HICON),
                ('hCursor', wintypes.HANDLE), ('hbrBackground', wintypes.HBRUSH),
                ('lpszMenuName', wintypes.LPCWSTR), ('lpszClassName', wintypes.LPCWSTR)]


_user32 = ctypes.WinDLL('user32', use_last_error=True)
_gdi32 = ctypes.WinDLL('gdi32', use_last_error=True)
_kernel32 = ctypes.WinDLL('kernel32', use_last_error=True)
_opengl32 = ctypes.WinDLL('opengl32', use_last_error=True)

_kernel32.GetModuleHandleW.argtypes = [wintypes.LPCWSTR]
_kernel32.GetModuleHandleW.restype = wintypes.HMODULE
_user32.RegisterClassW.argtypes = [_P(_WindowClass)]
_user32.RegisterClassW.restype = wintypes.ATOM
_user32.CreateWindowExW.argtypes = [wintypes.DWORD, wintypes.LPCWSTR, wintypes.LPCWSTR, wintypes.DWORD,
                                    ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_int, wintypes.HWND,
                                    wintypes.HMENU, wintypes.HINSTANCE, wintypes.LPVOID]
_user32.CreateWindowExW.restype = wintypes.HWND
_user32.DestroyWindow.argtypes = [wintypes.HWND]
_user32.GetDC.argtypes = [wintypes.HWND]
_user32.GetDC.restype = wintypes.HDC
_user32.ReleaseDC.argtypes = [wintypes.HWND, wintypes.HDC]
_gdi32.ChoosePixelFormat.argtypes = [wintypes.HDC, _P(_PixelFormat)]
_gdi32.SetPixelFormat.argtypes = [wintypes.HDC, ctypes.c_int, _P(_PixelFormat)]
_opengl32.wglCreateContext.argtypes = [wintypes.HDC]
_opengl32.wglCreateContext.restype = _HGLRC
_opengl32.wglMakeCurrent.argtypes = [wintypes.HDC, _HGLRC]
_opengl32.wglDeleteContext.argtypes = [_HGLRC]
_opengl32.wglGetProcAddress.argtypes = [ctypes.c_char_p]
_opengl32.wglGetProcAddress.restype = ctypes.c_void_p

# имя → (тип результата, типы аргументов); OpenGL 1.1 экспортирует opengl32.dll, остальное — драйвер
_FUNCTIONS = {
    'glGetString': (ctypes.c_char_p, _GLenum),
    'glGetError': (_GLenum,),
    'glViewport': (None, _GLint, _GLint, _GLsizei, _GLsizei),
    'glClearColor': (None, _GLfloat, _GLfloat, _GLfloat, _GLfloat),
    'glClear': (None, _GLbitfield),
    'glEnable': (None, _GLenum),
    'glDisable': (None, _GLenum),
    'glDepthFunc': (None, _GLenum),
    'glDrawArrays': (None, _GLenum, _GLint, _GLsizei),
    'glFinish': (None,),
    'glPixelStorei': (None, _GLenum, _GLint),
    'glReadPixels': (None, _GLint, _GLint, _GLsizei, _GLsizei, _GLenum, _GLenum, ctypes.c_void_p),
    'glGenTextures': (None, _GLsizei, _P(_GLuint)),
    'glDeleteTextures': (None, _GLsizei, _P(_GLuint)),
    'glBindTexture': (None, _GLenum, _GLuint),
    'glTexParameteri': (None, _GLenum, _GLenum, _GLint),
    'glTexImage2D': (None, _GLenum, _GLint, _GLint, _GLsizei, _GLsizei, _GLint, _GLenum, _GLenum, ctypes.c_void_p),
    'glActiveTexture': (None, _GLenum),
    'glGenFramebuffers': (None, _GLsizei, _P(_GLuint)),
    'glDeleteFramebuffers': (None, _GLsizei, _P(_GLuint)),
    'glBindFramebuffer': (None, _GLenum, _GLuint),
    'glCheckFramebufferStatus': (_GLenum, _GLenum),
    'glGenRenderbuffers': (None, _GLsizei, _P(_GLuint)),
    'glDeleteRenderbuffers': (None, _GLsizei, _P(_GLuint)),
    'glBindRenderbuffer': (None, _GLenum, _GLuint),
    'glRenderbufferStorage': (None, _GLenum, _GLenum, _GLsizei, _GLsizei),
    'glFramebufferRenderbuffer': (None, _GLenum, _GLenum, _GLenum, _GLuint),
    'glCreateShader': (_GLuint, _GLenum),
    'glDeleteShader': (None, _GLuint),
    'glShaderSource': (None, _GLuint, _GLsizei, _P(ctypes.c_char_p), _P(_GLint)),
    'glCompileShader': (None, _GLuint),
    'glGetShaderiv': (None, _GLuint, _GLenum, _P(_GLint)),
    'glGetShaderInfoLog': (None, _GLuint, _GLsizei, _P(_GLsizei), ctypes.c_char_p),
    'glCreateProgram': (_GLuint,),
    'glDeleteProgram': (None, _GLuint),
    'glAttachShader': (None, _GLuint, _GLuint),
    'glLinkProgram': (None, _GLuint),
    'glGetProgramiv': (None, _GLuint, _GLenum, _P(_GLint)),
    'glGetProgramInfoLog': (None, _GLuint, _GLsizei, _P(_GLsizei), ctypes.c_char_p),
    'glUseProgram': (None, _GLuint),
    'glGetUniformLocation': (_GLint, _GLuint, ctypes.c_char_p),
    'glUniform1i': (None, _GLint, _GLint),
    'glUniformMatrix4fv': (None, _GLint, _GLsizei, _GLboolean, _P(_GLfloat)),
    'glGenBuffers': (None, _GLsizei, _P(_GLuint)),
    'glDeleteBuffers': (None, _GLsizei, _P(_GLuint)),
    'glBindBuffer': (None, _GLenum, _GLuint),
    'glBufferData': (None, _GLenum, _GLsizeiptr, ctypes.c_void_p, _GLenum),
    'glGenVertexArrays': (None, _GLsizei, _P(_GLuint)),
    'glDeleteVertexArrays': (None, _GLsizei, _P(_GLuint)),
    'glBindVertexArray': (None, _GLuint),
    'glEnableVertexAttribArray': (None, _GLuint),
    'glVertexAttribPointer': (None, _GLuint, _GLint, _GLenum, _GLboolean, _GLsizei, ctypes.c_void_p),
}

_BAD_PROC_ADDRESSES = {1, 2, 3, ctypes.c_void_p(-1).value}


def _load(name, restype, argtypes):
    prototype = ctypes.WINFUNCTYPE(restype, *argtypes)
    try:
        return prototype((name, _opengl32))
    except AttributeError:
        pass
    address = _opengl32.wglGetProcAddress(name.encode('ascii'))
    if not address or address in _BAD_PROC_ADDRESSES:
        raise RuntimeError('драйвер не даёт функцию OpenGL ' + name)
    return prototype(address)


def _hidden_window():
    instance = _kernel32.GetModuleHandleW(None)
    window_class = _WindowClass()
    window_class.style = _CS_OWNDC
    window_class.lpfnWndProc = ctypes.cast(_user32.DefWindowProcW, ctypes.c_void_p).value
    window_class.hInstance = instance
    window_class.lpszClassName = _WINDOW_CLASS
    if not _user32.RegisterClassW(ctypes.byref(window_class)):
        error = ctypes.get_last_error()
        if error != _ERROR_CLASS_ALREADY_EXISTS:
            raise ctypes.WinError(error)
    window = _user32.CreateWindowExW(0, _WINDOW_CLASS, 'gl', _WS_POPUP, 0, 0, 1, 1, None, None, instance, None)
    if not window:
        raise ctypes.WinError(ctypes.get_last_error())
    return window


def _gen(function, count=1):
    ids = (_GLuint * count)()
    function(count, ids)
    return ids[0] if count == 1 else list(ids)


def _delete(function, name):
    ids = (_GLuint * 1)(name)
    function(1, ids)


class Context:
    """Контекст OpenGL на невидимом окне. Функции GL — атрибуты: gl.glClear(GL_COLOR_BUFFER_BIT)."""

    def __init__(self):
        self._window = _hidden_window()
        self._dc = _user32.GetDC(self._window)
        pixel_format = _PixelFormat(nSize=ctypes.sizeof(_PixelFormat), nVersion=1,
                                    dwFlags=_PFD_DRAW_TO_WINDOW | _PFD_SUPPORT_OPENGL | _PFD_DOUBLEBUFFER,
                                    iPixelType=_PFD_TYPE_RGBA, cColorBits=32, cAlphaBits=8, cDepthBits=24,
                                    cStencilBits=8, iLayerType=_PFD_MAIN_PLANE)
        index = _gdi32.ChoosePixelFormat(self._dc, ctypes.byref(pixel_format))
        if not index or not _gdi32.SetPixelFormat(self._dc, index, ctypes.byref(pixel_format)):
            self._release_window()
            raise RuntimeError('не удалось выбрать формат пикселей OpenGL')
        self._context = _opengl32.wglCreateContext(self._dc)
        if not self._context or not _opengl32.wglMakeCurrent(self._dc, self._context):
            self._release_window()
            raise RuntimeError('не удалось создать контекст OpenGL')
        try:
            for name, (restype, *argtypes) in _FUNCTIONS.items():
                setattr(self, name, _load(name, restype, argtypes))
            self.version = self.glGetString(GL_VERSION).decode('ascii', 'replace')
            self.renderer = self.glGetString(GL_RENDERER).decode('ascii', 'replace')
            major, minor = (int(part) for part in self.version.split()[0].split('.')[:2])
            if (major, minor) < MIN_VERSION:
                raise RuntimeError('нужен OpenGL %d.%d, драйвер даёт %s (%s)'
                                   % (MIN_VERSION + (self.version, self.renderer)))
        except Exception:
            self.close()
            raise

    def check(self, where):
        error = self.glGetError()
        if error:
            raise RuntimeError('ошибка OpenGL 0x%04X: %s' % (error, where))

    def close(self):
        if self._context:
            _opengl32.wglMakeCurrent(None, None)
            _opengl32.wglDeleteContext(self._context)
            self._context = None
        self._release_window()

    def _release_window(self):
        if self._window:
            _user32.ReleaseDC(self._window, self._dc)
            _user32.DestroyWindow(self._window)
            self._window = None

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        self.close()


class Framebuffer:
    """Кадр вне экрана: цвет RGBA8 и глубина 24 бита."""

    def __init__(self, gl, width, height):
        self.gl, self.width, self.height = gl, width, height
        self._color = _gen(gl.glGenRenderbuffers)
        gl.glBindRenderbuffer(GL_RENDERBUFFER, self._color)
        gl.glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, width, height)
        self._depth = _gen(gl.glGenRenderbuffers)
        gl.glBindRenderbuffer(GL_RENDERBUFFER, self._depth)
        gl.glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, width, height)
        self._framebuffer = _gen(gl.glGenFramebuffers)
        gl.glBindFramebuffer(GL_FRAMEBUFFER, self._framebuffer)
        gl.glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, self._color)
        gl.glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, self._depth)
        status = gl.glCheckFramebufferStatus(GL_FRAMEBUFFER)
        if status != GL_FRAMEBUFFER_COMPLETE:
            raise RuntimeError('кадровый буфер %dx%d не собран: 0x%04X' % (width, height, status))
        gl.check('Framebuffer')

    def bind(self):
        self.gl.glBindFramebuffer(GL_FRAMEBUFFER, self._framebuffer)
        self.gl.glViewport(0, 0, self.width, self.height)

    def clear(self, rgba=(0.0, 0.0, 0.0, 0.0)):
        self.gl.glClearColor(*rgba)
        self.gl.glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT)

    def read(self):
        """Пиксели кадра (height, width, 4) uint8; первая строка — верх (OpenGL читает снизу)."""
        self.bind()
        self.gl.glFinish()
        pixels = np.empty((self.height, self.width, 4), np.uint8)
        self.gl.glPixelStorei(GL_PACK_ALIGNMENT, 1)
        self.gl.glReadPixels(0, 0, self.width, self.height, GL_RGBA, GL_UNSIGNED_BYTE,
                             pixels.ctypes.data_as(ctypes.c_void_p))
        self.gl.check('glReadPixels')
        return pixels[::-1].copy()

    def delete(self):
        _delete(self.gl.glDeleteFramebuffers, self._framebuffer)
        _delete(self.gl.glDeleteRenderbuffers, self._color)
        _delete(self.gl.glDeleteRenderbuffers, self._depth)


class Texture:
    """Текстура RGBA8 из массива (height, width, 4) uint8, без сглаживания (как в Minecraft)."""

    def __init__(self, gl, pixels):
        pixels = np.ascontiguousarray(pixels, np.uint8)
        self.gl = gl
        self._texture = _gen(gl.glGenTextures)
        gl.glBindTexture(GL_TEXTURE_2D, self._texture)
        gl.glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        gl.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, pixels.shape[1], pixels.shape[0], 0, GL_RGBA, GL_UNSIGNED_BYTE,
                        pixels.ctypes.data_as(ctypes.c_void_p))
        for parameter, value in ((GL_TEXTURE_MIN_FILTER, GL_NEAREST), (GL_TEXTURE_MAG_FILTER, GL_NEAREST),
                                 (GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE), (GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)):
            gl.glTexParameteri(GL_TEXTURE_2D, parameter, value)
        gl.check('Texture')

    def bind(self, unit=0):
        self.gl.glActiveTexture(GL_TEXTURE0 + unit)
        self.gl.glBindTexture(GL_TEXTURE_2D, self._texture)

    def delete(self):
        _delete(self.gl.glDeleteTextures, self._texture)


class Program:
    """Шейдерная программа GLSL из вершинного и фрагментного шейдеров."""

    def __init__(self, gl, vertex_source, fragment_source):
        self.gl = gl
        shaders = [self._compile(GL_VERTEX_SHADER, vertex_source), self._compile(GL_FRAGMENT_SHADER, fragment_source)]
        self._program = gl.glCreateProgram()
        for shader in shaders:
            gl.glAttachShader(self._program, shader)
        gl.glLinkProgram(self._program)
        for shader in shaders:
            gl.glDeleteShader(shader)
        if not self._status(gl.glGetProgramiv, GL_LINK_STATUS):
            raise RuntimeError('шейдеры не связались:\n' + self._log(gl.glGetProgramiv, gl.glGetProgramInfoLog,
                                                                     self._program))
        self._uniforms = {}

    def _compile(self, kind, source):
        gl = self.gl
        shader = gl.glCreateShader(kind)
        text = ctypes.c_char_p(source.encode('utf-8'))
        gl.glShaderSource(shader, 1, ctypes.byref(text), None)
        gl.glCompileShader(shader)
        status = (_GLint * 1)()
        gl.glGetShaderiv(shader, GL_COMPILE_STATUS, status)
        if not status[0]:
            raise RuntimeError('шейдер не собрался:\n' + self._log(gl.glGetShaderiv, gl.glGetShaderInfoLog, shader))
        return shader

    def _status(self, query, what):
        value = (_GLint * 1)()
        query(self._program, what, value)
        return value[0]

    @staticmethod
    def _log(query, read, name):
        length = (_GLint * 1)()
        query(name, GL_INFO_LOG_LENGTH, length)
        text = ctypes.create_string_buffer(max(1, length[0]))
        read(name, len(text), None, text)
        return text.value.decode('utf-8', 'replace')

    def use(self):
        self.gl.glUseProgram(self._program)

    def _location(self, name):
        if name not in self._uniforms:
            self._uniforms[name] = self.gl.glGetUniformLocation(self._program, name.encode('ascii'))
        return self._uniforms[name]

    def set_int(self, name, value):
        self.gl.glUniform1i(self._location(name), value)

    def set_matrix(self, name, matrix):
        """Матрица 4x4 numpy в привычном порядке строк (OpenGL транспонирует сам)."""
        values = np.ascontiguousarray(matrix, np.float32)
        self.gl.glUniformMatrix4fv(self._location(name), 1, GL_TRUE, values.ctypes.data_as(_P(_GLfloat)))

    def delete(self):
        self.gl.glDeleteProgram(self._program)


class Mesh:
    """Треугольники в буфере видеокарты: массив float32 (вершины × поля) и раскладка полей.

    layout — список (location, сколько float) по порядку полей вершины, как в шейдере.
    """

    def __init__(self, gl, vertices, layout):
        vertices = np.ascontiguousarray(vertices, np.float32)
        self.gl, self.count = gl, len(vertices)
        self._array = _gen(gl.glGenVertexArrays)
        gl.glBindVertexArray(self._array)
        self._buffer = _gen(gl.glGenBuffers)
        gl.glBindBuffer(GL_ARRAY_BUFFER, self._buffer)
        gl.glBufferData(GL_ARRAY_BUFFER, vertices.nbytes, vertices.ctypes.data_as(ctypes.c_void_p), GL_STATIC_DRAW)
        stride = vertices.shape[1] * 4 if len(vertices) else 0
        offset = 0
        for location, size in layout:
            gl.glEnableVertexAttribArray(location)
            gl.glVertexAttribPointer(location, size, GL_FLOAT, GL_FALSE, stride, ctypes.c_void_p(offset))
            offset += size * 4
        gl.check('Mesh')

    def draw(self):
        self.gl.glBindVertexArray(self._array)
        self.gl.glDrawArrays(GL_TRIANGLES, 0, self.count)

    def delete(self):
        _delete(self.gl.glDeleteBuffers, self._buffer)
        _delete(self.gl.glDeleteVertexArrays, self._array)

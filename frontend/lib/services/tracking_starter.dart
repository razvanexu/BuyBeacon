class TrackingStarter {
  final Future<bool> Function() _isPermitted;
  final Future<bool> Function() _requestPermission;
  final Future<bool> Function() _start;

  bool _isRequested = false;
  bool _isStarted = false;
  Future<void>? _starting;

  TrackingStarter({
    required Future<bool> Function() isPermitted,
    required Future<bool> Function() requestPermission,
    required Future<bool> Function() start,
  }) : _isPermitted = isPermitted,
       _requestPermission = requestPermission,
       _start = start;

  bool get isStarted => _isStarted;

  Future<void> start() async {
    _isRequested = true;
    if (await _isPermitted() || await _requestPermission()) await _startOnce();
  }

  Future<void> retry() async {
    if (!_isRequested || _isStarted) return;
    if (await _isPermitted()) await _startOnce();
  }

  void stop() {
    _isRequested = false;
    _isStarted = false;
  }

  Future<void> _startOnce() async {
    if (!_isRequested || _isStarted) return;
    await (_starting ??= _run().whenComplete(() => _starting = null));
  }

  Future<void> _run() async {
    final started = await _start();
    _isStarted = started && _isRequested;
  }
}

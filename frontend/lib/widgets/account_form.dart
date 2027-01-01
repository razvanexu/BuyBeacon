import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:buy_beacon/widgets/form_link.dart';
import 'package:flutter/material.dart';

class AccountForm extends StatefulWidget {
  final String title;
  final String? intro;
  final String submitLabel;
  final Future<String?> Function() onSubmit;
  final List<Widget> Function(VoidCallback submit) fields;
  final List<Widget> footer;
  final Future<void> Function()? onResend;
  final String resendMessage;

  const AccountForm({
    super.key,
    required this.title,
    this.intro,
    required this.submitLabel,
    required this.onSubmit,
    required this.fields,
    this.footer = const [],
    this.onResend,
    this.resendMessage = 'Codul a fost retrimis.',
  });

  @override
  State<AccountForm> createState() => _AccountFormState();
}

class _AccountFormState extends State<AccountForm> {
  final GlobalKey<FormState> _formKey = GlobalKey<FormState>();
  bool _submitting = false;

  Future<void> _submit() async {
    if (_submitting || !_formKey.currentState!.validate()) return;
    FocusScope.of(context).unfocus();
    await _run(widget.onSubmit);
  }

  Future<void> _resend() async {
    if (_submitting) return;
    await _run(() async {
      await widget.onResend!();
      if (mounted) showMessage(context, widget.resendMessage);
      return null;
    });
  }

  Future<void> _run(Future<String?> Function() action) async {
    setState(() => _submitting = true);
    try {
      final message = await action();
      if (!mounted) return;
      if (message != null) {
        Navigator.pop(context, message);
      } else {
        setState(() => _submitting = false);
      }
    } catch (e) {
      if (!mounted) return;
      if (e is ApiException && e.code == ApiException.loginRequired) {
        Navigator.pop(context, errorMessage(e));
        return;
      }
      setState(() => _submitting = false);
      showMessage(context, errorMessage(e));
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final intro = widget.intro;
    return PopScope(
      canPop: !_submitting,
      child: Scaffold(
        appBar: AppBar(title: Text(widget.title)),
        body: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Form(
            key: _formKey,
            child: AutofillGroup(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                spacing: 16,
                children: [
                  if (intro != null)
                    Text(
                      intro,
                      style: theme.textTheme.bodyLarge!.copyWith(
                        color: theme.colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ...widget.fields(_submit),
                  FilledButton(
                    onPressed: _submitting ? null : _submit,
                    child: _submitting
                        ? const SizedBox.square(
                            dimension: 20,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : Text(widget.submitLabel),
                  ),
                  if (widget.onResend != null)
                    FormLink('Retrimite codul', onPressed: _submitting ? null : _resend),
                  if (!_submitting && widget.footer.isNotEmpty) Column(children: widget.footer),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

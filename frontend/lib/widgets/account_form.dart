import 'package:buy_beacon/services/api_exception.dart';
import 'package:buy_beacon/utils/error_messages.dart';
import 'package:buy_beacon/utils/messages.dart';
import 'package:flutter/material.dart';

class AccountForm extends StatefulWidget {
  final String title;
  final String submitLabel;
  final String successMessage;
  final Future<void> Function() onSubmit;
  final List<Widget> Function(VoidCallback submit) fields;
  final List<Widget> footer;

  const AccountForm({
    super.key,
    required this.title,
    required this.submitLabel,
    required this.successMessage,
    required this.onSubmit,
    required this.fields,
    this.footer = const [],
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
    setState(() => _submitting = true);
    try {
      await widget.onSubmit();
      if (mounted) Navigator.pop(context, widget.successMessage);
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
                  if (!_submitting) ...widget.footer,
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

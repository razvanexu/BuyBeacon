import 'package:buy_beacon/utils/map_pins.dart';
import 'package:flutter/material.dart';

class MapLegend extends StatelessWidget {
  const MapLegend({super.key});

  @override
  Widget build(BuildContext context) {
    return Wrap(
      spacing: 16,
      runSpacing: 4,
      children: [
        for (final (tone, text) in const [
          (PinTone.closest, 'Cel mai apropiat sau ales'),
          (PinTone.near, 'Sub 500 m'),
          (PinTone.far, 'Peste 500 m'),
        ])
          Row(
            mainAxisSize: MainAxisSize.min,
            spacing: 6,
            children: [
              Icon(Icons.circle, size: 12, color: tone.color),
              Flexible(child: Text(text, style: Theme.of(context).textTheme.bodySmall)),
            ],
          ),
      ],
    );
  }
}

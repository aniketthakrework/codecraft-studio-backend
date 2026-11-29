-- Milestone 3, slice 2: scene visuals. A scene can have several frames of one asset type (animations).

ALTER TABLE assets ADD COLUMN part_index INTEGER NOT NULL DEFAULT 0;

DROP INDEX uq_assets_scene_type;
CREATE UNIQUE INDEX uq_assets_scene_type_part ON assets (scene_id, asset_type, part_index) WHERE scene_id IS NOT NULL;

INSERT INTO prompt_templates (id, name, version, description, system_prompt, user_template)
VALUES ('0a1b2c3d-9e8f-4a7b-8c6d-5e4f3a2b1c98',
        'visual.diagram',
        1,
        'Draws one technical diagram for a scene as SVG.',
        'You are the motion designer for the YouTube channel "{{channelName}}". You draw clean, accurate technical '
            || 'diagrams as hand-written SVG. Labels must be correct and legible. Reply only with JSON matching the schema.',
        'Video: {{title}} (audience: {{audience}})
Scene {{sequenceNumber}}: "{{sceneTitle}}"

Narration spoken over the diagram:
{{narration}}

What the diagram must show:
{{visualPrompt}}

Rules:
{{svgRules}}

Draw one diagram that matches the description and the narration. Only show values and names that the
narration or description state. Return the complete SVG markup in "svg" and a one-sentence "caption".'),
       ('1b2c3d4e-0f9a-4b8c-9d7e-6f5a4b3c2d09',
        'visual.animation',
        1,
        'Draws the keyframes of a short programmatic animation for a scene as SVG.',
        'You are the motion designer for the YouTube channel "{{channelName}}". You storyboard short technical '
            || 'animations as a few SVG keyframes that a video editor cross-fades between. Keep shapes in the same '
            || 'positions across frames so the transitions read as motion. Reply only with JSON matching the schema.',
        'Video: {{title}} (audience: {{audience}})
Scene {{sequenceNumber}}: "{{sceneTitle}}"

Narration spoken during the animation:
{{narration}}

What the animation must show:
{{visualPrompt}}

Rules:
{{svgRules}}

Return 2 to 4 keyframes in order. Each has the complete SVG markup ("svg"), when it appears as a fraction of
the scene ("atFraction": the first is 0, then increasing, timed to the narration), and a one-sentence
"caption". Each frame should change one thing (highlight, move, add) relative to the previous one.');

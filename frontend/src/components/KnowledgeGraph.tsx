import { Box, Chip, Divider, Stack, Typography } from '@mui/material';
import type { GraphResponse } from '../api/types';

const typeColor: Record<string, string> = {
  Domain: '#315f72',
  Method: '#7a4d7e',
  Author: '#b86b2e',
  Institution: '#8b6f3d',
  Claim: '#5d7599',
  Paper: '#3f7d57'
};

const relationshipLegend = [
  'Paper cites paper',
  'Author writes paper',
  'Paper belongs to domain',
  'Paper uses method',
  'Paper supports claim',
  'Paper contradicts claim',
  'Paper affiliated with institution'
];

const graphExplanation = [
  'Papers are the core nodes in the graph.',
  'Authors, domains, methods, institutions, and claims show how research is connected.',
  'Citation links reveal which papers influence one another.',
  'The graph helps users move from a paper list to a research map.'
];

type Props = {
  graph?: GraphResponse;
};

const typeOrder = ['Paper', 'Author', 'Domain', 'Method', 'Claim', 'Institution'];
const svgWidth = 900;
const svgHeight = 460;
const columnWidth = 140;
const rowHeight = 72;
const startY = 110;
const nodeWidth = 112;
const nodeHeight = 34;

function truncateLabel(value: string, maxLength: number) {
  return value.length > maxLength ? `${value.slice(0, maxLength - 1)}…` : value;
}

export function KnowledgeGraph({ graph }: Props) {
  const nodes = graph?.nodes ?? [];
  const edges = graph?.edges ?? [];
  const groupedNodes = typeOrder.flatMap((type) =>
    [...nodes]
      .filter((node) => node.type === type)
      .sort((left, right) => right.influence - left.influence)
      .slice(0, 3)
  );

  const visibleIds = new Set(groupedNodes.map((node) => node.id));
  const visibleEdges = edges.filter((edge) => visibleIds.has(edge.source) && visibleIds.has(edge.target)).slice(0, 14);
  const positions = new Map<string, { x: number; y: number }>();

  typeOrder.forEach((type, columnIndex) => {
    [...nodes]
      .filter((node) => node.type === type)
      .sort((left, right) => right.influence - left.influence)
      .slice(0, 3)
      .forEach((node, rowIndex) => {
        positions.set(node.id, {
          x: 36 + columnIndex * columnWidth,
          y: startY + rowIndex * rowHeight
        });
      });
  });

  const counts = typeOrder.map((type) => ({
    type,
    count: nodes.filter((node) => node.type === type).length
  }));

  return (
    <Box>
      <Typography variant="h3" sx={{ mb: 1 }}>
        Knowledge Graph
      </Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        A knowledge graph is a map of relationships between research entities. In ResearchMind, it connects papers, authors, domains, methods, institutions, and claims so you can see how the field is structured.
      </Typography>
      <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap" sx={{ mb: 2 }}>
        {counts.map((item) => (
          <Chip
            key={item.type}
            label={`${item.type}: ${item.count}`}
            size="small"
            sx={{ borderColor: typeColor[item.type], color: typeColor[item.type] }}
            variant="outlined"
          />
        ))}
      </Stack>
      <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap" sx={{ mb: 2 }}>
        {Object.keys(typeColor).map((type) => (
          <Chip key={type} label={type} size="small" sx={{ borderColor: typeColor[type], color: typeColor[type] }} variant="outlined" />
        ))}
      </Stack>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
        The graph shows the strongest connections first, so the view stays readable instead of crowding every node at once.
      </Typography>
      <Box sx={{ width: '100%', overflowX: 'auto' }}>
        <svg width={svgWidth} height={svgHeight} role="img" aria-label="Interactive research knowledge graph preview">
          <rect width={svgWidth} height={svgHeight} rx="12" fill="#f4f7f5" />
          {typeOrder.map((type, index) => (
            <g key={type}>
              <text x={36 + index * columnWidth + nodeWidth / 2} y={38} textAnchor="middle" fill={typeColor[type]} fontSize="14" fontWeight={700}>
                {type}
              </text>
            </g>
          ))}
          {visibleEdges.map((edge) => {
            const source = positions.get(edge.source);
            const target = positions.get(edge.target);
            if (!source || !target) {
              return null;
            }
            return (
              <line
                key={`${edge.source}-${edge.target}-${edge.relationship}`}
                x1={source.x + nodeWidth / 2}
                y1={source.y + nodeHeight / 2}
                x2={target.x + nodeWidth / 2}
                y2={target.y + nodeHeight / 2}
                stroke="#96a3a0"
                strokeWidth={1 + edge.strength * 2}
                strokeOpacity="0.5"
              />
            );
          })}
          {groupedNodes.map((node) => {
            const position = positions.get(node.id);
            if (!position) {
              return null;
            }
            const color = typeColor[node.type] ?? '#5a6470';
            return (
              <g key={node.id}>
                <rect
                  x={position.x}
                  y={position.y}
                  width={nodeWidth}
                  height={nodeHeight}
                  rx={10}
                  fill={color}
                  opacity="0.95"
                />
                <text x={position.x + nodeWidth / 2} y={position.y + 22} textAnchor="middle" fill="#ffffff" fontSize="11" fontWeight={700}>
                  {truncateLabel(node.label, 16)}
                </text>
                <title>{`${node.label} - ${node.type}`}</title>
              </g>
            );
          })}
        </svg>
      </Box>
      <Divider sx={{ my: 2 }} />
      <Typography variant="body2" color="text.secondary">
        {nodes.length
          ? `Showing the top ${groupedNodes.length} nodes out of ${nodes.length} total to keep the graph readable.`
          : 'Search a topic to populate the graph with paper, author, domain, and method relationships.'}
      </Typography>
      <Box sx={{ mt: 1.5 }}>
        {graphExplanation.map((line) => (
          <Typography key={line} variant="body2" color="text.secondary">
            • {line}
          </Typography>
        ))}
      </Box>
    </Box>
  );
}

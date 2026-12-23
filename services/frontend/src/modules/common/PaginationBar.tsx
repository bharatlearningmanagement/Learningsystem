import { Box, MenuItem, Pagination, Stack, TextField, Typography } from "@mui/material";

export type PaginationBarProps = {
  totalItems: number;
  page: number; // 0-indexed
  pageSize: number;
  onPageChange: (nextPage: number) => void;
  onPageSizeChange?: (nextSize: number) => void;
  pageSizeOptions?: number[];
};

export default function PaginationBar({
  totalItems,
  page,
  pageSize,
  onPageChange,
  onPageSizeChange,
  pageSizeOptions = [5, 10, 20, 50],
}: PaginationBarProps) {
  const totalPages = Math.max(1, Math.ceil(totalItems / pageSize));
  const safePage = Math.min(page, totalPages - 1);
  const start = totalItems === 0 ? 0 : safePage * pageSize + 1;
  const end = Math.min(totalItems, (safePage + 1) * pageSize);

  return (
    <Box
      sx={{
        mt: 2,
        pt: 1.5,
        borderTop: 1,
        borderColor: "divider",
        display: "flex",
        flexWrap: "wrap",
        alignItems: "center",
        justifyContent: "space-between",
        gap: 1.5,
      }}
    >
      <Typography variant="body2" color="text.secondary">
        Showing {start}–{end} of {totalItems}
      </Typography>
      <Stack direction="row" spacing={2} sx={{ alignItems: "center", flexWrap: "wrap" }}>
        {onPageSizeChange && (
          <TextField
            select
            size="small"
            label="Rows"
            value={pageSize}
            onChange={(e) => {
              onPageSizeChange(Number(e.target.value));
              onPageChange(0);
            }}
            sx={{ minWidth: 80 }}
          >
            {pageSizeOptions.map((opt) => (
              <MenuItem key={opt} value={opt}>{opt}</MenuItem>
            ))}
          </TextField>
        )}
        <Pagination
          color="primary"
          size="small"
          count={totalPages}
          page={safePage + 1}
          onChange={(_, p) => onPageChange(p - 1)}
          showFirstButton
          showLastButton
        />
      </Stack>
    </Box>
  );
}

export function paginate<T>(items: T[], page: number, pageSize: number): T[] {
  const start = page * pageSize;
  return items.slice(start, start + pageSize);
}

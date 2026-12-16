import { Button, Container, Typography } from "@mui/material";
import { Link as RouterLink } from "react-router-dom";

export default function NotFoundPage() {
  return (
    <Container sx={{ py: 6 }}>
      <Typography variant="h4" component="h1" gutterBottom>Page not found</Typography>
      <Button component={RouterLink} to="/" variant="contained">Go home</Button>
    </Container>
  );
}